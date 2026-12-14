package com.mrfuzzihead.sync.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.storage.MapStorage;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.packet.PacketShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import ichun.common.core.network.PacketHandler;

/**
 * Unit tests for the static shell registry: registration de-duplication, chunk-loader bookkeeping, removal
 * side effects and the client synchronization paths.
 */
public class ShellHandlerTest {

    private static final String PLAYER_NAME = "Steve";

    private Logger originalLogger;
    private EnumMap<Side, FMLEmbeddedChannel> originalChannels;
    private Logger logger;

    @Before
    public void setUp() {
        ShellHandler.clear();

        originalLogger = Sync.logger;
        originalChannels = Sync.channels;

        logger = mock(Logger.class);
        Sync.logger = logger;
        Sync.channels = new EnumMap<Side, FMLEmbeddedChannel>(Side.class);
    }

    @After
    public void tearDown() {
        ShellHandler.clear();
        ShellHandler.setRegistryData(null);

        Sync.logger = originalLogger;
        Sync.channels = originalChannels;
    }

    @Test
    public void handlerCanBeInstantiated() {
        assertNotNull(new ShellHandler());
    }

    @Test
    public void addShellRegistersAndChunkLoadsWhenNotLoaded() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            chunkLoader.when(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell))
                .thenReturn(false);

            ShellHandler.addShell(PLAYER_NAME, shell, true);

            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell));
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
        assertTrue(ShellHandler.isShellAlreadyRegistered(shell));
    }

    @Test
    public void addShellSkipsChunkLoadWhenChunkAlreadyLoaded() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            chunkLoader.when(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell))
                .thenReturn(true);

            ShellHandler.addShell(PLAYER_NAME, shell, true);

            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell), never());
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
    }

    @Test
    public void addShellSkipsChunkLoadWhenNotRequested() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.addShell(PLAYER_NAME, shell, false);

            chunkLoader.verify(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell), never());
            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell), never());
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
    }

    @Test
    public void addShellDeduplicatesRegistrations() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            chunkLoader.when(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell))
                .thenReturn(false);

            ShellHandler.addShell(PLAYER_NAME, shell, true);
            ShellHandler.addShell(PLAYER_NAME, shell, true);

            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell), times(1));
        }

        assertEquals(
            1,
            ShellHandler.playerShells.get(PLAYER_NAME)
                .size());
    }

    @Test
    public void registeredShellLookupDoesNotGrowOnRepeatedRegistration() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            chunkLoader.when(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell))
                .thenReturn(false);

            for (int i = 0; i < 100; i++) {
                ShellHandler.addShell(PLAYER_NAME, shell, true);
            }

            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell), times(1));
        }

        // The identity set makes isShellAlreadyRegistered O(1); these assertions pin the membership semantics that
        // the lookup depends on rather than the data structure's timing.
        assertEquals(
            1,
            ShellHandler.playerShells.get(PLAYER_NAME)
                .size());
        assertEquals(1, registeredShells().size());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void removeShellRemovesItFromTheIdentitySet() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        ShellHandler.addShell(PLAYER_NAME, shell, false);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.removeShell(PLAYER_NAME, shell);
        }

        assertFalse(ShellHandler.isShellAlreadyRegistered(shell));
        assertTrue(registeredShells().isEmpty());
    }

    @Test
    public void removeShellIsIdempotentForAnUnknownShell() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.removeShell(PLAYER_NAME, shell);
            ShellHandler.removeShell(PLAYER_NAME, shell);
        }

        assertTrue(registeredShells().isEmpty());
    }

    @Test
    public void clearDropsEveryRegistryAndTheIdentitySet() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.addShell(PLAYER_NAME, shell, false);
        }

        ShellHandler.syncInProgress.put(PLAYER_NAME, shell);

        ShellHandler.clear();

        assertTrue(ShellHandler.playerShells.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
        assertTrue(registeredShells().isEmpty());
    }

    @Test
    public void isShellAlreadyRegisteredIgnoresUnknownTiles() {
        TileEntityDualVertical registered = newShell(4, 60, 8);
        TileEntityDualVertical other = newShell(9, 60, 8);

        ShellHandler.addShell(PLAYER_NAME, registered, false);

        assertTrue(ShellHandler.isShellAlreadyRegistered(registered));
        assertFalse(ShellHandler.isShellAlreadyRegistered(other));
    }

    @Test
    public void removeShellReleasesChunkLoaderResetsAndMarksBothBlocks() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        World world = shell.getWorldObj();

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.addShell(PLAYER_NAME, shell, false);

            ShellHandler.removeShell(PLAYER_NAME, shell);

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(shell));
        }

        assertFalse(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
        verify(shell).reset();
        verify(world).markBlockForUpdate(4, 60, 8);
        verify(world).markBlockForUpdate(4, 61, 8);
    }

    @Test
    public void removeShellWarnsAndDoesNothingWhenArgumentsAreNull() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.removeShell(null, shell);
            ShellHandler.removeShell(PLAYER_NAME, null);

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(any()), never());
        }

        verify(shell, never()).reset();

        ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
        verify(logger, times(2)).log(eq(Level.WARN), messages.capture());
        for (String message : messages.getAllValues()) {
            assertTrue(message.contains("Attempted to remove a shell but something was null for"));
        }
    }

    @Test
    public void updateAllSendsOneRosterPacket() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, shell, false);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, true);

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(1));

            assertTrue(sent.getValue() instanceof PacketShellList);
            List<TileEntityDualVertical> roster = ((PacketShellList) sent.getValue()).shells;
            assertEquals(1, roster.size());
            assertEquals(shell, roster.get(0));
        }
    }

    @Test
    public void updateAllFiltersByNameIgnoringCase() {
        TileEntityDualVertical ownShell = newShell(4, 60, 8);
        TileEntityDualVertical otherShell = newShell(20, 60, 40);
        EntityPlayer player = newPlayer("sTeVe");

        ShellHandler.addShell(PLAYER_NAME, ownShell, false);
        ShellHandler.addShell("Alex", otherShell, false);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, true);

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(1));

            PacketShellList listPacket = (PacketShellList) sent.getValue();
            assertEquals(1, listPacket.shells.size());
            assertEquals(ownShell, listPacket.shells.get(0));
        }
    }

    @Test
    public void updateAllSkipsTopShellsAndSendsNoEmptyPacket() {
        TileEntityDualVertical topShell = newShell(4, 60, 8);
        topShell.top = true;
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, topShell, false);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, true);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
        }
    }

    @Test
    public void updateAllRemovesStaleTileEntities() {
        TileEntityDualVertical stale = newShell(4, 60, 8);
        World world = stale.getWorldObj();
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, stale, false);

        when(world.getTileEntity(4, 60, 8)).thenReturn(null);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {

            ShellHandler.updatePlayerOfShells(player, null, true);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(stale));
        }

        assertFalse(ShellHandler.playerShells.containsEntry(PLAYER_NAME, stale));
        verify(stale).reset();
        verify(world).markBlockForUpdate(4, 60, 8);
        verify(world).markBlockForUpdate(4, 61, 8);
    }

    @Test
    public void updateAllKeepsLiveTileEntities() {
        TileEntityDualVertical live = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, live, false);

        when(
            live.getWorldObj()
                .getTileEntity(4, 60, 8)).thenReturn(live);
        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {

            ShellHandler.updatePlayerOfShells(player, null, true);

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(live), never());
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, live));
        verify(live, never()).reset();
    }

    @Test
    public void updateSingleShellSendsStateWithoutClearPacket() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, shell, false);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(PacketShellList.class), eq(player)), never());

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(1));
            assertEquals(shell, ((PacketShellState) sent.getValue()).dv);
        }
    }

    @Test
    public void updateSingleShellDoesNothingWhenShellIsNull() {
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, false);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
        }
    }

    @Test
    public void updateSingleShellSkipsTopShell() {
        TileEntityDualVertical topShell = newShell(4, 60, 8);
        topShell.top = true;
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, topShell, false);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
        }
    }

    @Test
    public void updatePlayerOfShellRemovalSendsRemovalPacketOnlyForBottomShell() {
        TileEntityDualVertical bottom = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShellRemoval(player, bottom);

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(1));
            assertTrue(((PacketShellState) sent.getValue()).remove);
            assertEquals(bottom, ((PacketShellState) sent.getValue()).dv);
        }
    }

    @Test
    public void updatePlayerOfShellRemovalSkipsTopShell() {
        TileEntityDualVertical top = newShell(4, 60, 8);
        top.top = true;
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShellRemoval(player, top);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
        }
    }

    @Test
    public void removeShellWithANullNameWarnsAndDoesNotThrow() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        ShellHandler.addShell(PLAYER_NAME, shell, false);

        ShellHandler.removeShell(null, shell);

        assertTrue(
            "a null name must not deregister anything",
            ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
        assertTrue(ShellHandler.isShellAlreadyRegistered(shell));
        verify(shell, never()).reset();

        ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
        verify(logger, times(1)).log(eq(Level.WARN), messages.capture());
        assertTrue(
            messages.getValue()
                .contains("Attempted to remove a shell but something was null for null"));
    }

    /**
     * The identity index is package-private in the production package, so the test reads it reflectively.
     */
    @SuppressWarnings("unchecked")
    private static Set<TileEntityDualVertical> registeredShells() {
        try {
            Field field = ShellHandler.class.getDeclaredField("registeredShells");
            field.setAccessible(true);
            return (Set<TileEntityDualVertical>) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("ShellHandler.registeredShells is not readable", e);
        }
    }

    private static EntityPlayer newPlayer(String name) {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn(name);
        return player;
    }

    // ------------------------------------------------------------------ persistent registry

    @Test
    public void addShellRecordsTheShellInThePersistentRegistry() throws Exception {
        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);
        TileEntityDualVertical shell = newShell(4, 60, 8);
        setDimension(shell.getWorldObj(), -1);

        ShellHandler.addShell(PLAYER_NAME, shell, false);

        List<ShellRegistryData.Record> records = data.forPlayer(PLAYER_NAME);
        assertEquals(1, records.size());
        assertEquals(-1, records.get(0).dimension);
        assertEquals(4, records.get(0).x);
        assertEquals(60, records.get(0).y);
        assertEquals(8, records.get(0).z);
    }

    @Test
    public void removeShellForgetsTheRecord() throws Exception {
        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);
        TileEntityDualVertical shell = newShell(4, 60, 8);
        setDimension(shell.getWorldObj(), 0);
        ShellHandler.addShell(PLAYER_NAME, shell, false);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.removeShell(PLAYER_NAME, shell);
        }

        assertEquals(0, data.size());
    }

    @Test
    public void clearKeepsThePersistedRecords() throws Exception {
        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);
        TileEntityDualVertical shell = newShell(4, 60, 8);
        setDimension(shell.getWorldObj(), 0);
        ShellHandler.addShell(PLAYER_NAME, shell, false);

        ShellHandler.clear();

        assertEquals("clear() is a live-registry reset, not a data wipe", 1, data.size());
        assertTrue(ShellHandler.playerShells.isEmpty());
    }

    @Test
    public void loadRegistryCreatesTheDataWhenTheSaveHasNone() {
        World world = mock(World.class);
        MapStorage storage = mock(MapStorage.class);
        world.mapStorage = storage;
        when(storage.loadData(ShellRegistryData.class, ShellRegistryData.DATA_NAME)).thenReturn(null);

        assertTrue(ShellHandler.loadRegistry(world));
        verify(storage).setData(eq(ShellRegistryData.DATA_NAME), any(ShellRegistryData.class));
        assertTrue(ShellHandler.getRegistryData() != null);
    }

    @Test
    public void loadRegistryReusesTheExistingData() {
        World world = mock(World.class);
        MapStorage storage = mock(MapStorage.class);
        ShellRegistryData existing = new ShellRegistryData();
        world.mapStorage = storage;
        when(storage.loadData(ShellRegistryData.class, ShellRegistryData.DATA_NAME)).thenReturn(existing);

        assertTrue(ShellHandler.loadRegistry(world));
        assertTrue(existing == ShellHandler.getRegistryData());
        verify(storage, never()).setData(any(String.class), any(ShellRegistryData.class));
    }

    @Test
    public void loadRegistryIgnoresANullWorld() {
        assertFalse(ShellHandler.loadRegistry(null));
    }

    @Test
    public void loadRegistryIgnoresAWorldWithoutStorage() {
        World world = mock(World.class);
        world.mapStorage = null;
        assertFalse(ShellHandler.loadRegistry(world));
    }

    @Test
    public void removeStoredReportsWhetherARecordWasRemoved() {
        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);
        ShellRegistryData.Record record = new ShellRegistryData.Record("Alice", "Home", "storage", 0, 4, 60, 8, false);
        data.add(record);

        assertTrue(ShellHandler.removeStored(record));
        assertFalse(ShellHandler.removeStored(record));
        assertEquals(0, data.size());
    }

    @Test
    public void addShellSkipsRecordingWhenWorldProviderOrNameIsMissing() throws Exception {
        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);

        TileEntityDualVertical noWorld = mock(TileEntityDualVertical.class);
        when(noWorld.getWorldObj()).thenReturn(null);
        ShellHandler.addShell(PLAYER_NAME, noWorld, false);

        TileEntityDualVertical noProvider = newShell(1, 60, 1);
        ShellHandler.addShell(PLAYER_NAME, noProvider, false);

        TileEntityDualVertical nullName = newShell(2, 60, 2);
        setDimension(nullName.getWorldObj(), 0);
        when(nullName.getPlayerName()).thenReturn(null);
        ShellHandler.addShell(PLAYER_NAME, nullName, false);

        TileEntityDualVertical emptyName = newShell(3, 60, 3);
        setDimension(emptyName.getWorldObj(), 0);
        when(emptyName.getPlayerName()).thenReturn("");
        ShellHandler.addShell(PLAYER_NAME, emptyName, false);

        assertEquals(0, data.size());
    }

    @Test
    public void addShellSkipsRecordingANullTileEntity() {
        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);

        ShellHandler.addShell(PLAYER_NAME, null, false);

        assertEquals(0, data.size());
    }

    @Test
    public void removeShellSkipsForgettingWhenWorldOrProviderIsMissing() throws Exception {
        ShellRegistryData data = new ShellRegistryData();
        ShellHandler.setRegistryData(data);

        TileEntityDualVertical noWorld = mock(TileEntityDualVertical.class);
        when(noWorld.getWorldObj()).thenReturn(null);

        TileEntityDualVertical noProvider = newShell(1, 60, 1);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.removeShell(PLAYER_NAME, noWorld);
            ShellHandler.removeShell(PLAYER_NAME, noProvider);
        }

        assertEquals(0, data.size());
    }

    @Test
    public void storedShellsWithoutARegistryIsEmpty() {
        ShellHandler.setRegistryData(null);
        assertTrue(
            ShellHandler.storedShells(PLAYER_NAME)
                .isEmpty());
        assertFalse(ShellHandler.removeStored(new ShellRegistryData.Record("Alice", "", "storage", 0, 1, 2, 3, false)));
    }

    private static void setDimension(World world, int dimensionId) throws Exception {
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        Field field = World.class.getField("provider");
        field.setAccessible(true);
        field.set(world, provider);
    }

    private static TileEntityDualVertical newShell(int x, int y, int z) {
        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        shell.xCoord = x;
        shell.yCoord = y;
        shell.zCoord = z;

        World world = mock(World.class);
        when(world.getTileEntity(x, y, z)).thenReturn(shell);
        when(shell.getWorldObj()).thenReturn(world);
        when(shell.getPlayerName()).thenReturn(PLAYER_NAME);
        return shell;
    }
}
