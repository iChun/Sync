package com.mrfuzzihead.sync.common.shell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map.Entry;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import org.apache.logging.log4j.Level;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.packet.PacketShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import ichun.common.core.network.PacketHandler;

public class ShellHandler {

    public static SetMultimap<String, TileEntityDualVertical> playerShells = HashMultimap.create();
    public static HashMap<String, TileEntityDualVertical> syncInProgress = new HashMap<>();

    /**
     * Identity-based membership index for {@link #playerShells}. {@code SetMultimap#containsValue(Object)} walks every
     * shell of every player, which made the per-tick registration check grow quadratically with the
     * number of blocks and shells. This set answers the same question in constant time, keyed by reference identity so
     * it matches how tile entities are compared elsewhere in the registry.
     */
    static final Set<TileEntityDualVertical> registeredShells = Collections
        .newSetFromMap(new IdentityHashMap<TileEntityDualVertical, Boolean>());

    /**
     * Save-file registry for the current world, loaded on world load and detached on server stop. Null on the client
     * and in unit tests until a test installs one.
     */
    private static ShellRegistryData registryData;

    public static void addShell(String playerName, TileEntityDualVertical dualVertical, boolean shouldChunkLoad) {
        if (!registeredShells.add(dualVertical)) {
            return;
        }

        playerShells.put(playerName, dualVertical);
        record(dualVertical);
        if (shouldChunkLoad && !ChunkLoadHandler.isAlreadyChunkLoaded(dualVertical)) {
            ChunkLoadHandler.addShellAsChunkloader(dualVertical);
        }
    }

    public static void removeShell(String playerName, TileEntityDualVertical dualVertical) {
        if (playerName != null && dualVertical != null) {
            forget(dualVertical);
            registeredShells.remove(dualVertical);
            playerShells.remove(playerName, dualVertical);
            ChunkLoadHandler.removeShellAsChunkloader(dualVertical);
            dualVertical.reset();
            TileEntityDualVertical.markPairForUpdate(dualVertical);
        } else {
            Sync.logger.log(
                Level.WARN,
                String.format(
                    "Attempted to remove a shell but something was null for %s at %s",
                    playerName,
                    dualVertical));
        }
    }

    public static boolean isShellAlreadyRegistered(TileEntityDualVertical dualVertical) {
        return registeredShells.contains(dualVertical);
    }

    /**
     * Drops every registry. Called on server stop so a shutdown cannot retain stale tile entities from the last world.
     */
    public static void clear() {
        playerShells.clear();
        syncInProgress.clear();
        registeredShells.clear();
    }

    public static void updatePlayerOfShells(EntityPlayer player, TileEntityDualVertical dv, boolean all) {
        ArrayList<TileEntityDualVertical> dvs = new ArrayList<>();
        ArrayList<TileEntityDualVertical> remove = new ArrayList<>();
        if (all) {
            for (Entry<String, TileEntityDualVertical> e : playerShells.entries()) {
                if (e.getKey()
                    .equalsIgnoreCase(player.getCommandSenderName())) {
                    TileEntityDualVertical dualVertical = e.getValue();
                    if (dualVertical.getWorldObj()
                        .getTileEntity(dualVertical.xCoord, dualVertical.yCoord, dualVertical.zCoord) == dualVertical) {
                        dvs.add(dualVertical);
                    } else {
                        remove.add(dualVertical);
                    }
                }
            }
        } else if (dv != null) {
            dvs.add(dv);
        }

        if (all) {
            List<TileEntityDualVertical> roster = new ArrayList<>();
            for (TileEntityDualVertical dv1 : dvs) {
                if (!dv1.top) {
                    roster.add(dv1);
                }
            }
            if (!roster.isEmpty()) {
                PacketHandler.sendToPlayer(Sync.channels, new PacketShellList(roster), player);
            }
        } else {
            for (TileEntityDualVertical dv1 : dvs) {
                if (!dv1.top) {
                    PacketHandler.sendToPlayer(Sync.channels, new PacketShellState(dv1, false), player);
                }
            }
        }

        for (TileEntityDualVertical dv1x : remove) {
            removeShell(dv1x.getPlayerName(), dv1x);
        }
    }

    public static void updatePlayerOfShellRemoval(EntityPlayer player, TileEntityDualVertical dv) {
        if (!dv.top) {
            PacketHandler.sendToPlayer(Sync.channels, new PacketShellState(dv, true), player);
        }
    }

    // ------------------------------------------------------------------ persistent registry

    /**
     * Loads (or creates) the shell registry for the given world and makes it current. Called for the overworld only,
     * so every dimension shares one record set.
     *
     * @return true when a registry was installed
     */
    public static boolean loadRegistry(World world) {
        if (world == null || world.mapStorage == null) {
            return false;
        }

        ShellRegistryData data = (ShellRegistryData) world.mapStorage
            .loadData(ShellRegistryData.class, ShellRegistryData.DATA_NAME);
        if (data == null) {
            data = new ShellRegistryData();
            world.mapStorage.setData(ShellRegistryData.DATA_NAME, data);
        }

        registryData = data;
        return true;
    }

    /** Detaches the save-file registry, for example on server stop. The data itself is left on disk. */
    public static void unloadRegistry() {
        registryData = null;
    }

    public static ShellRegistryData getRegistryData() {
        return registryData;
    }

    /** Installs a registry, primarily for tests and tooling. */
    public static void setRegistryData(ShellRegistryData data) {
        registryData = data;
    }

    /** Persisted shells owned by the given player, whether or not their chunks are loaded. */
    public static List<ShellRegistryData.Record> storedShells(String playerName) {
        return registryData == null ? java.util.Collections.<ShellRegistryData.Record>emptyList()
            : registryData.forPlayer(playerName);
    }

    /** Removes a persisted record. */
    public static boolean removeStored(ShellRegistryData.Record record) {
        return registryData != null && registryData.remove(record);
    }

    /**
     * Records a live shell in the save-file registry. A unit without a world or provider (test doubles, or a unit
     * being torn down) is skipped rather than guessed at.
     */
    private static void record(TileEntityDualVertical dualVertical) {
        if (registryData == null || dualVertical == null
            || dualVertical.getWorldObj() == null
            || dualVertical.getWorldObj().provider == null
            || dualVertical.getPlayerName() == null
            || dualVertical.getPlayerName()
                .isEmpty()) {
            return;
        }

        registryData.add(ShellRegistryData.Record.of(dualVertical));
    }

    /** Forgets a live shell in the save-file registry. */
    private static void forget(TileEntityDualVertical dualVertical) {
        if (registryData == null || dualVertical == null
            || dualVertical.getWorldObj() == null
            || dualVertical.getWorldObj().provider == null) {
            return;
        }

        registryData.remove(
            dualVertical.getPlayerName(),
            dualVertical.getWorldObj().provider.dimensionId,
            dualVertical.xCoord,
            dualVertical.yCoord,
            dualVertical.zCoord);
    }
}
