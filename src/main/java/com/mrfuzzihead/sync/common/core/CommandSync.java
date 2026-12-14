package com.mrfuzzihead.sync.common.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map.Entry;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.PlayerNotFoundException;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

/**
 * Operator tooling for the shell registry. Every sub-command takes exactly one player name, works from the registry
 * rather than a live player lookup, and is restricted to permission level 4 so a shell stuck "in limbo" can always be
 * repaired.
 */
public class CommandSync extends CommandBase {

    public String getCommandName() {
        return "sync";
    }

    public String getCommandUsage(ICommandSender iCommandSender) {
        return StatCollector.translateToLocal("chat.command.sync.usage");
    }

    public int getRequiredPermissionLevel() {
        return 4;
    }

    public void processCommand(ICommandSender iCommandSender, String[] args) {
        if (args.length == 2) {
            if (args[0].equals("clear")) {
                clear(iCommandSender, args[1]);
                return;
            }

            if (args[0].equals("list")) {
                list(iCommandSender, args[1]);
                return;
            }

            if (args[0].equals("reset")) {
                reset(iCommandSender, args[1]);
                return;
            }
        }

        iCommandSender.addChatMessage(new ChatComponentTranslation("chat.command.sync.usage", new Object[0]));
    }

    private void clear(ICommandSender iCommandSender, String playerName) {
        EntityPlayer entityPlayer = getPlayer(iCommandSender, playerName);
        if (entityPlayer != null) {
            ShellHandler.syncInProgress.remove(playerName);
            entityPlayer.getEntityData()
                .setBoolean("isDeathSyncing", false);
            func_152373_a(
                iCommandSender,
                this,
                "chat.command.clear.success",
                new Object[] { iCommandSender.getCommandSenderName(), playerName });
        }
    }

    private void list(ICommandSender iCommandSender, String playerName) {
        List<Entry<String, TileEntityDualVertical>> shells = shellsOf(playerName);
        List<ShellRegistryData.Record> stored = ShellHandler.storedShells(playerName);

        if (shells.isEmpty() && stored.isEmpty()) {
            iCommandSender
                .addChatMessage(new ChatComponentTranslation("chat.command.list.none", new Object[] { playerName }));
            return;
        }

        for (Entry<String, TileEntityDualVertical> shell : shells) {
            iCommandSender.addChatMessage(
                new ChatComponentTranslation("chat.command.list.line", new Object[] { describe(shell.getValue()) }));
        }

        // Persisted records whose chunk is not loaded: the whole point of the save-file registry.
        for (ShellRegistryData.Record record : stored) {
            if (!isLive(shells, record)) {
                iCommandSender.addChatMessage(
                    new ChatComponentTranslation("chat.command.list.stored", new Object[] { describe(record) }));
            }
        }
    }

    private void reset(ICommandSender iCommandSender, String playerName) {
        List<Entry<String, TileEntityDualVertical>> shells = shellsOf(playerName);

        for (Entry<String, TileEntityDualVertical> entry : shells) {
            TileEntityDualVertical shell = entry.getValue();
            shell.resyncPlayer = TileEntityDualVertical.RESYNC_ABORT;
            if (shell instanceof TileEntityShellStorage) {
                ((TileEntityShellStorage) shell).syncing = false;
            }

            // Resets the tile entity, releases the chunk ticket and marks both halves for a render update.
            ShellHandler.removeShell(entry.getKey(), shell);
        }

        ShellHandler.syncInProgress.remove(playerName);

        int storedRemoved = 0;
        for (ShellRegistryData.Record record : ShellHandler.storedShells(playerName)) {
            if (ShellHandler.removeStored(record)) {
                storedRemoved++;
            }
        }

        EntityPlayer entityPlayer = findOnlinePlayer(iCommandSender, playerName);
        if (entityPlayer != null) {
            entityPlayer.getEntityData()
                .setBoolean("isDeathSyncing", false);
        }

        func_152373_a(
            iCommandSender,
            this,
            "chat.command.reset.success",
            new Object[] { iCommandSender.getCommandSenderName(), shells.size() + storedRemoved, playerName });
    }

    private EntityPlayer findOnlinePlayer(ICommandSender iCommandSender, String playerName) {
        try {
            return getPlayer(iCommandSender, playerName);
        } catch (PlayerNotFoundException e) {
            return null;
        }
    }

    /**
     * Snapshot of the shells registered to a player name, so callers can remove entries while iterating. Shell names
     * are
     * stored verbatim, but the lookup is case-insensitive because players type their own name.
     */
    private static List<Entry<String, TileEntityDualVertical>> shellsOf(String playerName) {
        List<Entry<String, TileEntityDualVertical>> shells = new ArrayList<>();
        for (Entry<String, TileEntityDualVertical> entry : ShellHandler.playerShells.entries()) {
            if (entry.getKey()
                .equalsIgnoreCase(playerName)) {
                shells.add(entry);
            }
        }

        return shells;
    }

    /** True when a persisted record still has a live tile entity in the registry. */
    private static boolean isLive(List<Entry<String, TileEntityDualVertical>> shells, ShellRegistryData.Record record) {
        for (Entry<String, TileEntityDualVertical> entry : shells) {
            TileEntityDualVertical shell = entry.getValue();
            if (shell.xCoord == record.x && shell.yCoord == record.y
                && shell.zCoord == record.z
                && dimensionOf(shell) == record.dimension) {
                return true;
            }
        }
        return false;
    }

    /** One line for a persisted shell whose chunk is not loaded. */
    private static String describe(ShellRegistryData.Record record) {
        return "at " + record.x
            + ", "
            + record.y
            + ", "
            + record.z
            + " (dim "
            + record.dimension
            + ") type="
            + record.type
            + " home="
            + record.home
            + (record.name.isEmpty() ? "" : " name=" + record.name)
            + " (unloaded)";
    }

    /**
     * One diagnostic line for a shell: position, dimension, type, home flag, build progress and the state that decides
     * whether the shell is stuck.
     */
    private static String describe(TileEntityDualVertical shell) {
        String state = "";
        if (shell instanceof TileEntityShellStorage) {
            TileEntityShellStorage storage = (TileEntityShellStorage) shell;
            state = " syncing=" + storage.syncing + " occupied=" + storage.occupied;
        }

        return "at " + shell.xCoord
            + ", "
            + shell.yCoord
            + ", "
            + shell.zCoord
            + " (dim "
            + dimensionOf(shell)
            + ") type="
            + typeOf(shell)
            + " home="
            + shell.isHomeUnit
            + " progress="
            + progressOf(shell)
            + " resyncPlayer="
            + shell.resyncPlayer
            + " canSavePlayer="
            + shell.canSavePlayer
            + state
            + " ticket="
            + ChunkLoadHandler.shellTickets.containsKey(shell);
    }

    private static int dimensionOf(TileEntityDualVertical shell) {
        World world = shell.getWorldObj();
        return world == null || world.provider == null ? 0 : world.provider.dimensionId;
    }

    private static String typeOf(TileEntityDualVertical shell) {
        if (shell instanceof TileEntityShellStorage) {
            return "storage";
        }

        if (shell instanceof TileEntityShellConstructor) {
            return "constructor";
        }

        return shell.getClass()
            .getSimpleName();
    }

    private static String progressOf(TileEntityDualVertical shell) {
        if (shell instanceof TileEntityShellConstructor) {
            return String.valueOf(((TileEntityShellConstructor) shell).constructionProgress);
        }

        return "n/a";
    }
}
