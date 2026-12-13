package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.common.core.CommandSync;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

/**
 * Covers {@code /sync} argument handling, the chat feedback for each usage branch and the state changes performed by
 * {@code /sync clear <player>}.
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
        ShellHandler.syncInProgress.clear();
    }

    @After
    public void tearDown() {
        ShellHandler.syncInProgress.clear();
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
    public void clearWithoutAPlayerShowsTheClearUsage() {
        command.processCommand(sender, new String[] { "clear" });

        assertEquals("chat.command.clear.usage", lastChatTranslationKey());
    }

    @Test
    public void clearWithTooManyArgumentsShowsTheClearUsage() {
        command.processCommand(sender, new String[] { "clear", "Bob", "extra" });

        assertEquals("chat.command.clear.usage", lastChatTranslationKey());
        commandBase.verify(() -> CommandBase.getPlayer(any(ICommandSender.class), anyString()), never());
    }

    @Test
    public void unknownSubCommandShowsTheClearUsage() {
        command.processCommand(sender, new String[] { "explode" });

        assertEquals("chat.command.clear.usage", lastChatTranslationKey());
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

    private String lastChatTranslationKey() {
        ArgumentCaptor<ChatComponentTranslation> message = ArgumentCaptor.forClass(ChatComponentTranslation.class);
        verify(sender).addChatMessage(message.capture());
        return message.getValue()
            .getKey();
    }
}
