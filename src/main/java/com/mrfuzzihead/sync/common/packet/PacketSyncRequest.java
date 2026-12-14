package com.mrfuzzihead.sync.common.packet;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.api.SyncStartEvent;
import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import ichun.common.core.network.PacketHandler;
import io.netty.buffer.ByteBuf;

public class PacketSyncRequest extends AbstractPacket {

    public int xCoord;
    public int yCoord;
    public int zCoord;
    public int dimID;
    public int shellPosX;
    public int shellPosY;
    public int shellPosZ;
    public int shellDimID;
    public boolean confirmed;

    public PacketSyncRequest() {}

    public PacketSyncRequest(int xCoord, int yCoord, int zCoord, int dimID, int shellPosX, int shellPosY, int shellPosZ,
        int shellDimID) {
        this(xCoord, yCoord, zCoord, dimID, shellPosX, shellPosY, shellPosZ, shellDimID, false);
    }

    public PacketSyncRequest(int xCoord, int yCoord, int zCoord, int dimID, int shellPosX, int shellPosY, int shellPosZ,
        int shellDimID, boolean confirmed) {
        this.xCoord = xCoord;
        this.yCoord = yCoord;
        this.zCoord = zCoord;
        this.dimID = dimID;
        this.shellPosX = shellPosX;
        this.shellPosY = shellPosY;
        this.shellPosZ = shellPosZ;
        this.shellDimID = shellDimID;
        this.confirmed = confirmed;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        PacketBuf.writePos(buffer, this.xCoord, this.yCoord, this.zCoord);
        buffer.writeInt(this.dimID);
        PacketBuf.writePos(buffer, this.shellPosX, this.shellPosY, this.shellPosZ);
        buffer.writeInt(this.shellDimID);
        buffer.writeBoolean(this.confirmed);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        PacketBuf.Pos pos = PacketBuf.readPos(buffer);
        this.xCoord = pos.x;
        this.yCoord = pos.y;
        this.zCoord = pos.z;
        this.dimID = buffer.readInt();
        PacketBuf.Pos shellPos = PacketBuf.readPos(buffer);
        this.shellPosX = shellPos.x;
        this.shellPosY = shellPos.y;
        this.shellPosZ = shellPos.z;
        this.shellDimID = buffer.readInt();
        // Older senders omitted the confirmation byte; treat a 32-byte frame as unconfirmed.
        this.confirmed = buffer.readableBytes() >= 1 && buffer.readBoolean();
    }

    public void execute(Side side, EntityPlayer player) {
        // iChunUtil executes packets on the netty thread; the queue moves the world writes to the server tick.
        if (side == Side.SERVER) {
            ServerTaskQueue.enqueue(() -> executeOnServer(player));
        }
        // This packet is server-bound only, so the client branch is deliberately inert.
    }

    private void executeOnServer(EntityPlayer player) {
        boolean valid = false;
        WorldServer worldOri = DimensionManager.getWorld(this.dimID);
        WorldServer world = DimensionManager.getWorld(this.shellDimID);
        if (world == null) {
            sendChatWarning(player, "chat.sync.targetUnavailable");
        } else if (worldOri != null) {
            boolean chunkLoaded = isChunkLoaded(world, this.shellPosX >> 4, this.shellPosZ >> 4);
            TileEntity oriTe = worldOri.getTileEntity(this.xCoord, this.yCoord, this.zCoord);
            TileEntity te = world.getTileEntity(this.shellPosX, this.shellPosY, this.shellPosZ);
            if (!(te instanceof TileEntityDualVertical)) {
                sendChatWarning(player, "chat.sync.targetUnavailable");
            } else if (oriTe instanceof TileEntityDualVertical) {
                if (!chunkLoaded) {
                    if (!this.confirmed) {
                        if (player instanceof EntityPlayerMP) {
                            PacketHandler.sendToPlayer(
                                Sync.channels,
                                new PacketSyncConfirm(this.shellPosX, this.shellPosY, this.shellPosZ, this.shellDimID),
                                player);
                        }
                        refreshShellList(player);
                        return;
                    }
                    sendChatWarning(player, "chat.sync.targetChunkUnloaded");
                }
                if (!(player instanceof EntityPlayerMP)) {
                    refreshShellList(player);
                    return;
                }

                TileEntityDualVertical originShell = bottomHalf((TileEntityDualVertical) oriTe);
                TileEntityDualVertical targetShell = bottomHalf((TileEntityDualVertical) te);
                if (originShell == null || targetShell == null) {
                    refreshShellList(player);
                    return;
                }

                if (!(originShell instanceof TileEntityShellStorage)) {
                    refreshShellList(player);
                    return;
                }

                if (player.dimension != this.dimID) {
                    refreshShellList(player);
                    return;
                }

                if (player.getDistanceSq(this.xCoord + 0.5D, this.yCoord, this.zCoord + 0.5D) > 1.0D) {
                    refreshShellList(player);
                    return;
                }

                if (originShell == targetShell) {
                    refreshShellList(player);
                    return;
                }

                if (this.dimID != this.shellDimID) {
                    int allow = Sync.config.getSessionInt("allowCrossDimensional");
                    if (allow == 0) {
                        refreshShellList(player);
                        return;
                    }

                    if (allow == 1 && (this.dimID == 1 || this.shellDimID == 1)) {
                        refreshShellList(player);
                        return;
                    }
                }

                if (Sync.isDimensionBlacklisted(this.dimID) || Sync.isDimensionBlacklisted(this.shellDimID)) {
                    refreshShellList(player);
                    return;
                }

                if (originShell.getPlayerName()
                    .equalsIgnoreCase(player.getCommandSenderName())
                    && targetShell.getPlayerName()
                        .equalsIgnoreCase(player.getCommandSenderName())) {
                    if (targetShell instanceof TileEntityShellConstructor) {
                        TileEntityShellConstructor sc = (TileEntityShellConstructor) targetShell;
                        if (sc.constructionProgress < Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                            refreshShellList(player);
                            return;
                        }
                    }

                    if (targetShell instanceof TileEntityShellStorage) {
                        TileEntityShellStorage ss = (TileEntityShellStorage) targetShell;
                        if (!ss.syncing) {
                            refreshShellList(player);
                            return;
                        }
                    }

                    // Every validation gate has passed; nothing has been mutated yet, so a listener may still cancel.
                    if (MinecraftForge.EVENT_BUS.post(
                        new SyncStartEvent(
                            player,
                            targetShell,
                            originShell.getPlayerNBT(),
                            targetShell.getPlayerNBT(),
                            targetShell.xCoord,
                            targetShell.yCoord,
                            targetShell.zCoord))) {
                        refreshShellList(player);
                        return;
                    }

                    if (originShell instanceof TileEntityShellStorage) {
                        TileEntityShellStorage ss = (TileEntityShellStorage) originShell;
                        ss.setPlayerName(player.getCommandSenderName());
                        ss.occupied = true;
                        ss.occupationTime = 40;
                        ss.syncing = true;
                        player.extinguish();
                        NBTTagCompound tag = new NBTTagCompound();
                        player.writeToNBT(tag);
                        tag.setInteger(
                            "sync_playerGameMode",
                            ((EntityPlayerMP) player).theItemInWorldManager.getGameType()
                                .getID());
                        ss.setPlayerNBT(tag);
                        TileEntityDualVertical.markPairForUpdate(worldOri, ss.xCoord, ss.yCoord, ss.zCoord, ss.top);
                    }

                    PacketHandler.sendToPlayer(
                        Sync.channels,
                        new PacketZoomCamera(
                            this.xCoord,
                            this.yCoord,
                            this.zCoord,
                            this.dimID,
                            originShell.face,
                            false,
                            false),
                        player);
                    targetShell.resyncPlayer = TileEntityDualVertical.RESYNC_START;
                    originShell.canSavePlayer = -1;
                    targetShell.resyncOrigin = originShell;
                    ShellHandler.syncInProgress.put(player.getCommandSenderName(), targetShell);
                    PacketHandler.sendToAll(Sync.channels, new PacketPlayerDeath(player.getCommandSenderName(), false));
                    valid = true;
                }
            }
        }

        if (!valid) {
            refreshShellList(player);
        }
    }

    private static void refreshShellList(EntityPlayer player) {
        ShellHandler.updatePlayerOfShells(player, null, true);
    }

    private static boolean isChunkLoaded(WorldServer world, int chunkX, int chunkZ) {
        IChunkProvider provider = world.getChunkProvider();
        return provider == null || provider.chunkExists(chunkX, chunkZ);
    }

    private static void sendChatWarning(EntityPlayer player, String key) {
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).addChatMessage(new ChatComponentTranslation(key, new Object[0]));
        }
    }

    /**
     * Resolves the requested tile entity to its bottom half. A request that addresses the top half of a placed shell
     * is served by that half's pair, since only the bottom half runs resync work in
     * {@link TileEntityDualVertical#updateEntity()}. Returns null when a top half has no usable pair.
     */
    private static TileEntityDualVertical bottomHalf(TileEntityDualVertical tile) {
        if (!tile.top) {
            return tile;
        }

        TileEntityDualVertical pair = tile.pair;
        if (pair == null || pair.getClass() != tile.getClass()) {
            return null;
        }

        return pair;
    }
}
