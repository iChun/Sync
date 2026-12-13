package com.mrfuzzihead.sync.common.shell;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map.Entry;

import net.minecraft.entity.player.EntityPlayer;

import org.apache.logging.log4j.Level;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import ichun.common.core.network.PacketHandler;

public class ShellHandler {

    public static SetMultimap<String, TileEntityDualVertical> playerShells = HashMultimap.create();
    public static HashMap<String, TileEntityDualVertical> syncInProgress = new HashMap<>();

    public static void addShell(String playerName, TileEntityDualVertical dualVertical, boolean shouldChunkLoad) {
        if (!playerShells.containsEntry(playerName, dualVertical)) {
            playerShells.put(playerName, dualVertical);
            if (shouldChunkLoad && !ChunkLoadHandler.isAlreadyChunkLoaded(dualVertical)) {
                ChunkLoadHandler.addShellAsChunkloader(dualVertical);
            }
        }
    }

    public static void removeShell(String playerName, TileEntityDualVertical dualVertical) {
        if (playerName != null && dualVertical != null) {
            playerShells.remove(playerName, dualVertical);
            ChunkLoadHandler.removeShellAsChunkloader(dualVertical);
            dualVertical.reset();
            dualVertical.getWorldObj()
                .markBlockForUpdate(dualVertical.xCoord, dualVertical.yCoord, dualVertical.zCoord);
            dualVertical.getWorldObj()
                .markBlockForUpdate(dualVertical.xCoord, dualVertical.yCoord + 1, dualVertical.zCoord);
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
        return playerShells.containsValue(dualVertical);
    }

    public static void updatePlayerOfShells(EntityPlayer player, TileEntityDualVertical dv, boolean all) {
        ArrayList<TileEntityDualVertical> dvs = new ArrayList<>();
        ArrayList<TileEntityDualVertical> remove = new ArrayList<>();
        if (all) {
            PacketHandler.sendToPlayer(Sync.channels, new PacketClearShellList(), player);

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

        for (TileEntityDualVertical dv1 : dvs) {
            if (!dv1.top) {
                PacketHandler.sendToPlayer(Sync.channels, new PacketShellState(dv1, false), player);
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
}
