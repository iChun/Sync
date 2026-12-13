package com.mrfuzzihead.sync.common.core;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map.Entry;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.LoadingCallback;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.ForgeChunkManager.Type;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.UnmodifiableIterator;
import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.ObfuscationReflectionHelper;

public class ChunkLoadHandler implements LoadingCallback {

    public static final HashMap<TileEntityDualVertical, Ticket> shellTickets = new HashMap<>();

    public void ticketsLoaded(List<Ticket> tickets, World world) {
        for (Ticket ticket : tickets) {
            if (ticket != null) {
                TileEntity te = world.getTileEntity(
                    ticket.getModData()
                        .getInteger("shellX"),
                    ticket.getModData()
                        .getInteger("shellY"),
                    ticket.getModData()
                        .getInteger("shellZ"));
                if (te instanceof TileEntityDualVertical) {
                    TileEntityDualVertical dv = (TileEntityDualVertical) te;
                    Ticket ticket1 = shellTickets.get(dv);
                    if (ticket1 != null) {
                        ForgeChunkManager.releaseTicket(ticket1);
                    }

                    shellTickets.put(dv, ticket);
                    ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(dv.xCoord >> 4, dv.zCoord >> 4));
                } else {
                    ForgeChunkManager.releaseTicket(ticket);
                }
            }
        }
    }

    public static void removeShellAsChunkloader(TileEntityDualVertical dv) {
        Ticket ticket = shellTickets.get(dv);
        if (ticket != null) {
            ForgeChunkManager.releaseTicket(ticket);
        }

        shellTickets.remove(dv);
        EntityPlayer player = FMLCommonHandler.instance()
            .getMinecraftServerInstance()
            .getConfigurationManager()
            .func_152612_a(dv.getPlayerName());
        if (player != null) {
            ShellHandler.updatePlayerOfShellRemoval(player, dv);
        }
    }

    public static void addShellAsChunkloader(TileEntityDualVertical dv) {
        if (dv != null) {
            ChunkCoordIntPair chunkCoordIntPair = new ChunkCoordIntPair(dv.xCoord >> 4, dv.zCoord >> 4);
            if (!isAlreadyChunkLoaded(chunkCoordIntPair, dv.getWorldObj().provider.dimensionId)) {
                Ticket ticket = shellTickets.get(dv);
                if (ticket == null) {
                    ticket = ForgeChunkManager.requestTicket(Sync.instance, dv.getWorldObj(), Type.NORMAL);
                }

                if (ticket != null) {
                    ticket.getModData()
                        .setInteger("shellX", dv.xCoord);
                    ticket.getModData()
                        .setInteger("shellY", dv.yCoord);
                    ticket.getModData()
                        .setInteger("shellZ", dv.zCoord);
                    ForgeChunkManager.forceChunk(ticket, chunkCoordIntPair);
                    if (Sync.config.getInt("allowChunkLoading") == 0) {
                        try {
                            LinkedHashSet<ChunkCoordIntPair> requestedChunks = (LinkedHashSet<ChunkCoordIntPair>) ObfuscationReflectionHelper
                                .getPrivateValue(Ticket.class, ticket, new String[] { "requestedChunks" });
                            requestedChunks.clear();
                        } catch (Exception var4) {
                            var4.printStackTrace();
                        }
                    }
                }

                shellTickets.put(dv, ticket);
                EntityPlayer player = FMLCommonHandler.instance()
                    .getMinecraftServerInstance()
                    .getConfigurationManager()
                    .func_152612_a(dv.getPlayerName());
                if (player != null) {
                    ShellHandler.updatePlayerOfShells(player, null, true);
                }
            }
        }
    }

    public static boolean isAlreadyChunkLoaded(TileEntityDualVertical dualVertical) {
        ChunkCoordIntPair chunkCoordIntPair = new ChunkCoordIntPair(dualVertical.xCoord >> 4, dualVertical.zCoord >> 4);
        return shellTickets.containsKey(dualVertical)
            || isAlreadyChunkLoaded(chunkCoordIntPair, dualVertical.getWorldObj().provider.dimensionId);
    }

    public static boolean isAlreadyChunkLoaded(ChunkCoordIntPair chunkCoordIntPair, int dimID) {
        for (Entry<TileEntityDualVertical, Ticket> set : shellTickets.entrySet()) {
            if (set != null && set.getValue() != null) {
                ImmutableSet loadedChunks = set.getValue()
                    .getChunkList();
                if (loadedChunks != null && set.getValue().world.provider.dimensionId == dimID) {
                    UnmodifiableIterator var5 = loadedChunks.iterator();

                    while (var5.hasNext()) {
                        Object obj = var5.next();
                        ChunkCoordIntPair theChunks = (ChunkCoordIntPair) obj;
                        if (theChunks.equals(chunkCoordIntPair)) {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }
}
