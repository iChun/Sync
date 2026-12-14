package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.PlayerNotFoundException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.core.CommandSync;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

/**
 * Covers {@code /sync} argument handling, the chat feedback for each usage branch, the state changes performed by
 * {@code /sync clear <player>} and the operator tooling added by {@code /sync list} and {@code /sync reset}.
 */
public class CommandSyncTest {

    private MockedStatic<CommandBase> commandBase;
    private ICommandSender sender;
    private CommandSync command;

    @Before
    public void setUp() {
        commandBase = Mockito.mockStatic(CommandBase.class);
        sender = mock(ICommandSender.class);
        when(sender.getCommandSenderName()).thenReturn("Alice");
        command = new CommandSync();
        ShellHandler.clear();
        ShellHandler.setRegistryData(null);
        ChunkLoadHandler.shellTickets.clear();
    }

    @After
    public void tearDown() {
        ShellHandler.clear();
        ShellHandler.setRegistryData(null);
        ChunkLoadHandler.shellTickets.clear();
        commandBase.close();
    }

    @Test
    public void commandNameAndUsageAreSync() {
        assertEquals("sync", command.getCommandName());
        assertEquals("chat.command.sync.usage", command.getCommandUsage(sender));
    }

    @Test
    public void noArgumentsShowsTheSyncUsage() {
        command.processCommand(sender, new String[0]);

        assertEquals("chat.command.sync.usage", lastChatTranslationKey());
        commandBase.verify(() -> CommandBase.getPlayer(any(ICommandSender.class), anyString()), never());
    }

    @Test
    public void oneArgumentShowsTheSyncUsage() {
        command.processCommand(sender, new String[] { "clear" });

        assertEquals("chat.command.sync.usage", lastChatTranslationKey());
        commandBase.verify(() -> CommandBase.getPlayer(any(ICommandSender.class), anyString()), never());
    }

    @Test
    public void clearWithTooManyArgumentsShowsTheSyncUsage() {
        command.processCommand(sender, new String[] { "clear", "Bob", "extra" });

        assertEquals("chat.command.sync.usage", lastChatTranslationKey());
        commandBase.verify(() -> CommandBase.getPlayer(any(ICommandSender.class), anyString()), never());
    }

    @Test
    public void unknownSubCommandShowsTheSyncUsage() {
        command.processCommand(sender, new String[] { "explode" });

        assertEquals("chat.command.sync.usage", lastChatTranslationKey());
    }

    @Test
    public void clearDropsTheSyncInProgressEntryAndNotifiesTheSender() {
        EntityPlayerMP player = mock(EntityPlayerMP.class);
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        when(player.getEntityData()).thenReturn(data);

        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        ShellHandler.syncInProgress.put("Bob", shell);

        commandBase.when(() -> CommandBase.getPlayer(sender, "Bob"))
            .thenReturn(player);

        command.processCommand(sender, new String[] { "clear", "Bob" });

        assertFalse("clear must drop the in-progress sync", ShellHandler.syncInProgress.containsKey("Bob"));
        assertFalse("clear must clear the persisted death-sync flag", data.getBoolean("isDeathSyncing"));

        commandBase.verify(
            () -> CommandBase
                .func_152373_a(eq(sender), any(ICommand.class), eq("chat.command.clear.success"), any(Object[].class)));

        commandBase.verify(() -> CommandBase.getPlayer(sender, "Bob"));
    }

    @Test
    public void clearBroadcastsSenderAndTargetNames() {
        EntityPlayerMP player = mock(EntityPlayerMP.class);
        when(player.getEntityData()).thenReturn(new NBTTagCompound());
        commandBase.when(() -> CommandBase.getPlayer(sender, "Bob"))
            .thenReturn(player);

        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        command.processCommand(sender, new String[] { "clear", "Bob" });

        commandBase.verify(
            () -> CommandBase
                .func_152373_a(any(ICommandSender.class), any(ICommand.class), anyString(), params.capture()));

        Object[] values = params.getValue();
        assertEquals(2, values.length);
        assertEquals("Alice", values[0]);
        assertEquals("Bob", values[1]);
    }

    @Test
    public void clearIgnoresMissingPlayers() {
        commandBase.when(() -> CommandBase.getPlayer(sender, "Ghost"))
            .thenReturn(null);

        command.processCommand(sender, new String[] { "clear", "Ghost" });

        commandBase.verify(
            () -> CommandBase
                .func_152373_a(any(ICommandSender.class), any(ICommand.class), anyString(), any(Object[].class)),
            never());
        verify(sender, never()).addChatMessage(any(ChatComponentTranslation.class));
        assertNull(ShellHandler.syncInProgress.get("Ghost"));
    }

    @Test
    public void listPrintsEachShellWithCoordinatesAndDiagnostics() throws Exception {
        TileEntityShellStorage storage = mock(TileEntityShellStorage.class);
        storage.xCoord = 10;
        storage.yCoord = 64;
        storage.zCoord = -3;
        storage.resyncPlayer = 75;
        storage.canSavePlayer = 12;
        storage.isHomeUnit = true;
        storage.syncing = true;
        storage.occupied = false;
        when(storage.getWorldObj()).thenReturn(world(0));

        TileEntityShellConstructor constructor = mock(TileEntityShellConstructor.class);
        constructor.xCoord = 4;
        constructor.yCoord = 60;
        constructor.zCoord = 8;
        constructor.resyncPlayer = 0;
        constructor.constructionProgress = 42.5F;
        when(constructor.getWorldObj()).thenReturn(world(7));

        ShellHandler.addShell("Bob", storage, false);
        ShellHandler.addShell("Bob", constructor, false);

        command.processCommand(sender, new String[] { "list", "Bob" });

        List<ChatComponentTranslation> messages = chatMessages(2);
        String storageLine = null;
        String constructorLine = null;
        for (ChatComponentTranslation message : messages) {
            String line = lineOf(message);
            if (line.contains("type=storage")) {
                storageLine = line;
            } else if (line.contains("type=constructor")) {
                constructorLine = line;
            }
        }

        assertTrue("no storage line in " + storageLine, storageLine != null);
        assertTrue(storageLine, storageLine.contains("10, 64, -3"));
        assertTrue(storageLine, storageLine.contains("dim 0"));
        assertTrue(storageLine, storageLine.contains("resyncPlayer=75"));
        assertTrue(storageLine, storageLine.contains("canSavePlayer=12"));
        assertTrue(storageLine, storageLine.contains("syncing=true"));
        assertTrue(storageLine, storageLine.contains("occupied=false"));
        assertTrue(storageLine, storageLine.contains("home=true"));

        assertTrue("no constructor line in " + constructorLine, constructorLine != null);
        assertTrue(constructorLine, constructorLine.contains("4, 60, 8"));
        assertTrue(constructorLine, constructorLine.contains("dim 7"));
        assertTrue(constructorLine, constructorLine.contains("resyncPlayer=0"));
        assertTrue(constructorLine, constructorLine.contains("progress=42.5"));
    }

    @Test
    public void listReportsWhenThePlayerHasNoShells() {
        command.processCommand(sender, new String[] { "list", "Ghost" });

        List<ChatComponentTranslation> messages = chatMessages(1);
        ChatComponentTranslation message = messages.get(0);
        assertEquals("chat.command.list.none", message.getKey());
        assertEquals(1, message.getFormatArgs().length);
        assertEquals("Ghost", message.getFormatArgs()[0]);
        assertFalse(lineOf(message).contains(", "));
    }

    @Test
    public void resetClearsTheRegistryAndTheResyncState() throws Exception {
        World world = world(0);
        TileEntityShellStorage shell = mock(TileEntityShellStorage.class);
        shell.xCoord = 10;
        shell.yCoord = 64;
        shell.zCoord = -3;
        shell.resyncPlayer = 120;
        shell.syncing = true;
        when(shell.getWorldObj()).thenReturn(world);
        when(shell.getPlayerName()).thenReturn("Bob");
        ShellHandler.addShell("Bob", shell, false);
        ShellHandler.syncInProgress.put("Bob", shell);

        EntityPlayerMP player = mock(EntityPlayerMP.class);
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        when(player.getEntityData()).thenReturn(data);
        commandBase.when(() -> CommandBase.getPlayer(sender, "Bob"))
            .thenReturn(player);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = Mockito.mockStatic(ChunkLoadHandler.class)) {
            command.processCommand(sender, new String[] { "reset", "Bob" });

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(shell));
        }

        assertTrue("reset must drop the registry entry", ShellHandler.playerShells.isEmpty());
        assertTrue("reset must drop the in-progress sync", ShellHandler.syncInProgress.isEmpty());
        verify(shell).reset();
        assertEquals(TileEntityDualVertical.RESYNC_ABORT, shell.resyncPlayer);
        assertFalse("reset must clear the storage lock", shell.syncing);
        verify(world).markBlockForUpdate(10, 64, -3);
        verify(world).markBlockForUpdate(10, 65, -3);
        assertFalse("reset must clear the persisted death-sync flag", data.getBoolean("isDeathSyncing"));

        commandBase.verify(
            () -> CommandBase
                .func_152373_a(eq(sender), any(ICommand.class), eq("chat.command.reset.success"), any(Object[].class)));
    }

    @Test
    public void listShowsPersistedShellsForUnloadedChunks() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(new ShellRegistryData.Record("Bob", "Home", "storage", 0, 10, 64, -3, true));
        ShellHandler.setRegistryData(data);

        command.processCommand(sender, new String[] { "list", "Bob" });

        List<ChatComponentTranslation> messages = chatMessages(1);
        assertEquals(
            "chat.command.list.stored",
            messages.get(0)
                .getKey());
        String line = lineOf(messages.get(0));
        assertTrue(line, line.contains("10, 64, -3"));
        assertTrue(line, line.contains("type=storage"));
        assertTrue(line, line.contains("(unloaded)"));
    }

    @Test
    public void listDoesNotDuplicateALiveShellThatIsAlsoPersisted() throws Exception {
        TileEntityShellStorage storage = mock(TileEntityShellStorage.class);
        storage.xCoord = 1;
        storage.yCoord = 60;
        storage.zCoord = 2;
        when(storage.getWorldObj()).thenReturn(world(0));
        when(storage.getPlayerName()).thenReturn("Bob");

        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);
        ShellHandler.addShell("Bob", storage, false);

        command.processCommand(sender, new String[] { "list", "Bob" });

        List<ChatComponentTranslation> messages = chatMessages(1);
        assertEquals(
            "chat.command.list.line",
            messages.get(0)
                .getKey());
        assertFalse(lineOf(messages.get(0)).contains("unloaded"));
    }

    @Test
    public void resetRemovesPersistedRecordsEvenWhenNothingIsLoaded() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(new ShellRegistryData.Record("Bob", "Home", "storage", -1, 10, 64, -3, true));
        data.add(new ShellRegistryData.Record("Bob", "", "constructor", 0, 4, 60, 8, false));
        ShellHandler.setRegistryData(data);

        command.processCommand(sender, new String[] { "reset", "Bob" });

        assertEquals(0, data.size());
        commandBase.verify(
            () -> CommandBase
                .func_152373_a(eq(sender), any(ICommand.class), eq("chat.command.reset.success"), any(Object[].class)));
    }

    @Test
    public void resetWorksForAnOfflinePlayer() throws Exception {
        TileEntityShellConstructor shell = mock(TileEntityShellConstructor.class);
        shell.xCoord = 1;
        shell.yCoord = 60;
        shell.zCoord = 2;
        shell.resyncPlayer = 120;
        when(shell.getWorldObj()).thenReturn(world(0));
        when(shell.getPlayerName()).thenReturn("Ghost");
        ShellHandler.addShell("Ghost", shell, false);

        commandBase.when(() -> CommandBase.getPlayer(sender, "Ghost"))
            .thenThrow(new PlayerNotFoundException());

        try (MockedStatic<ChunkLoadHandler> chunkLoader = Mockito.mockStatic(ChunkLoadHandler.class)) {
            command.processCommand(sender, new String[] { "reset", "Ghost" });

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(shell));
        }

        assertTrue(ShellHandler.playerShells.isEmpty());
        assertEquals(TileEntityDualVertical.RESYNC_ABORT, shell.resyncPlayer);
        commandBase.verify(
            () -> CommandBase
                .func_152373_a(eq(sender), any(ICommand.class), eq("chat.command.reset.success"), any(Object[].class)));
    }

    @Test
    public void requiresOperatorPermission() {
        assertEquals(4, command.getRequiredPermissionLevel());
    }

    @Test
    public void getCommandUsageIsTranslated() {
        try (MockedStatic<StatCollector> statCollector = Mockito.mockStatic(StatCollector.class)) {
            statCollector.when(() -> StatCollector.translateToLocal("chat.command.sync.usage"))
                .thenReturn("/Sync <clear|list|reset> <player>");

            assertEquals("/Sync <clear|list|reset> <player>", command.getCommandUsage(sender));

            statCollector.verify(() -> StatCollector.translateToLocal("chat.command.sync.usage"));
        }
    }

    @Test
    public void unknownSubCommandWithTwoArgumentsShowsTheSyncUsage() {
        command.processCommand(sender, new String[] { "explode", "Bob" });

        assertEquals("chat.command.sync.usage", lastChatTranslationKey());
        commandBase.verify(() -> CommandBase.getPlayer(any(ICommandSender.class), anyString()), never());
    }

    @Test
    public void listIgnoresShellsRegisteredToAnotherPlayer() {
        TileEntityDualVertical bobShell = mock(TileEntityDualVertical.class);
        bobShell.xCoord = 1;
        bobShell.yCoord = 60;
        bobShell.zCoord = 2;
        ShellHandler.playerShells.put("Bob", bobShell);

        command.processCommand(sender, new String[] { "list", "Alice" });

        assertEquals("chat.command.list.none", lastChatTranslationKey());
    }

    @Test
    public void listReportsPersistedRecordsThatDoNotMatchTheLiveShell() throws Exception {
        TileEntityShellStorage storage = mock(TileEntityShellStorage.class);
        storage.xCoord = 1;
        storage.yCoord = 60;
        storage.zCoord = 2;
        when(storage.getWorldObj()).thenReturn(world(0));

        ShellRegistryData data = new ShellRegistryData();
        data.add(new ShellRegistryData.Record("Bob", "", "storage", 0, 2, 60, 2, true));
        data.add(new ShellRegistryData.Record("Bob", "", "storage", 0, 1, 61, 2, true));
        data.add(new ShellRegistryData.Record("Bob", "", "storage", 0, 1, 60, 3, true));
        data.add(new ShellRegistryData.Record("Bob", "Home", "storage", 7, 1, 60, 2, true));
        ShellHandler.setRegistryData(data);
        ShellHandler.addShell("Bob", storage, false);

        command.processCommand(sender, new String[] { "list", "Bob" });

        List<ChatComponentTranslation> messages = chatMessages(5);
        int unloaded = 0;
        boolean named = false;
        for (ChatComponentTranslation message : messages) {
            String line = lineOf(message);
            if (line.contains("(unloaded)")) {
                unloaded++;
            }
            if (line.contains("name=Home")) {
                named = true;
            }
        }
        assertEquals(4, unloaded);
        assertTrue(named);
    }

    @Test
    public void listOmitsTheNameSuffixForStoredShellsWithoutAName() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(new ShellRegistryData.Record("Bob", "", "storage", 0, 10, 64, -3, true));
        ShellHandler.setRegistryData(data);

        command.processCommand(sender, new String[] { "list", "Bob" });

        String line = lineOf(chatMessages(1).get(0));
        assertTrue(line, line.contains("type=storage"));
        assertFalse(line, line.contains("name="));
    }

    @Test
    public void resetReportsTheNumberOfRemovedStoredShells() {
        ShellRegistryData.Record first = new ShellRegistryData.Record("Bob", "", "storage", 0, 1, 2, 3, false);
        ShellRegistryData.Record second = new ShellRegistryData.Record("Bob", "", "storage", 0, 4, 5, 6, false);

        try (MockedStatic<ShellHandler> shellHandler = Mockito.mockStatic(ShellHandler.class)) {
            shellHandler.when(() -> ShellHandler.storedShells("Bob"))
                .thenReturn(java.util.Arrays.asList(first, second));
            shellHandler.when(() -> ShellHandler.removeStored(first))
                .thenReturn(true);
            shellHandler.when(() -> ShellHandler.removeStored(second))
                .thenReturn(true);

            command.processCommand(sender, new String[] { "reset", "Bob" });
        }

        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        commandBase.verify(
            () -> CommandBase
                .func_152373_a(eq(sender), any(ICommand.class), eq("chat.command.reset.success"), params.capture()));
        assertEquals(2, params.getValue()[1]);
    }

    @Test
    public void listDescribesGenericShellsAndMissingWorldProviders() throws Exception {
        TileEntityDualVertical plain = mock(TileEntityDualVertical.class);
        plain.xCoord = 1;
        plain.yCoord = 2;
        plain.zCoord = 3;
        when(plain.getWorldObj()).thenReturn(null);
        ShellHandler.addShell("Bob", plain, false);

        World providerless = mock(World.class);
        TileEntityDualVertical noProvider = mock(TileEntityDualVertical.class);
        noProvider.xCoord = 4;
        noProvider.yCoord = 5;
        noProvider.zCoord = 6;
        when(noProvider.getWorldObj()).thenReturn(providerless);
        ShellHandler.addShell("Bob", noProvider, false);

        command.processCommand(sender, new String[] { "list", "Bob" });

        List<ChatComponentTranslation> messages = chatMessages(2);
        boolean sawGenericType = false;
        String genericType = plain.getClass()
            .getSimpleName();
        for (ChatComponentTranslation message : messages) {
            String line = lineOf(message);
            assertTrue(line, line.contains("dim 0"));
            assertTrue(line, line.contains("progress=n/a"));
            assertFalse(line, line.contains("type=storage"));
            assertFalse(line, line.contains("type=constructor"));
            if (line.contains("type=" + genericType)) {
                sawGenericType = true;
            }
        }
        assertTrue("generic shells must report their simple class name", sawGenericType);
    }

    @Test
    public void resetCountsOnlyRecordsThatWereActuallyRemoved() {
        ShellRegistryData.Record record = new ShellRegistryData.Record("Bob", "", "storage", 0, 1, 2, 3, false);

        try (MockedStatic<ShellHandler> shellHandler = Mockito.mockStatic(ShellHandler.class)) {
            shellHandler.when(() -> ShellHandler.storedShells("Bob"))
                .thenReturn(java.util.Collections.singletonList(record));
            shellHandler.when(() -> ShellHandler.removeStored(record))
                .thenReturn(false);

            command.processCommand(sender, new String[] { "reset", "Bob" });

            shellHandler.verify(() -> ShellHandler.removeStored(record));
        }

        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        commandBase.verify(
            () -> CommandBase
                .func_152373_a(eq(sender), any(ICommand.class), eq("chat.command.reset.success"), params.capture()));
        assertEquals(0, params.getValue()[1]);
    }

    private static World world(int dimensionId) throws Exception {
        World world = mock(World.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        Field field = World.class.getDeclaredField("provider");
        field.setAccessible(true);
        field.set(world, provider);
        return world;
    }

    private List<ChatComponentTranslation> chatMessages(int expected) {
        ArgumentCaptor<ChatComponentTranslation> messages = ArgumentCaptor.forClass(ChatComponentTranslation.class);
        verify(sender, times(expected)).addChatMessage(messages.capture());
        return messages.getAllValues();
    }

    private static String lineOf(ChatComponentTranslation message) {
        Object[] args = message.getFormatArgs();
        return message.getKey() + " " + (args == null || args.length == 0 ? "" : String.valueOf(args[0]));
    }

    private String lastChatTranslationKey() {
        ArgumentCaptor<ChatComponentTranslation> message = ArgumentCaptor.forClass(ChatComponentTranslation.class);
        verify(sender).addChatMessage(message.capture());
        return message.getValue()
            .getKey();
    }
}
