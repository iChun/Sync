package com.mrfuzzihead.sync.common.packet;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;

import com.mrfuzzihead.sync.api.SyncStartEvent;
import com.mrfuzzihead.sync.common.Sync;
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

    public PacketSyncRequest() {}

    public PacketSyncRequest(int xCoord, int yCoord, int zCoord, int dimID, int shellPosX, int shellPosY, int shellPosZ,
        int shellDimID) {
        this.xCoord = xCoord;
        this.yCoord = yCoord;
        this.zCoord = zCoord;
        this.dimID = dimID;
        this.shellPosX = shellPosX;
        this.shellPosY = shellPosY;
        this.shellPosZ = shellPosZ;
        this.shellDimID = shellDimID;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        buffer.writeInt(this.xCoord);
        buffer.writeInt(this.yCoord);
        buffer.writeInt(this.zCoord);
        buffer.writeInt(this.dimID);
        buffer.writeInt(this.shellPosX);
        buffer.writeInt(this.shellPosY);
        buffer.writeInt(this.shellPosZ);
        buffer.writeInt(this.shellDimID);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        this.xCoord = buffer.readInt();
        this.yCoord = buffer.readInt();
        this.zCoord = buffer.readInt();
        this.dimID = buffer.readInt();
        this.shellPosX = buffer.readInt();
        this.shellPosY = buffer.readInt();
        this.shellPosZ = buffer.readInt();
        this.shellDimID = buffer.readInt();
    }

    public void execute(Side side, EntityPlayer player) {
        boolean valid = false;
        WorldServer worldOri = DimensionManager.getWorld(this.dimID);
        WorldServer world = DimensionManager.getWorld(this.shellDimID);
        if (worldOri != null && world != null) {
            TileEntity oriTe = worldOri.getTileEntity(this.xCoord, this.yCoord, this.zCoord);
            TileEntity te = world.getTileEntity(this.shellPosX, this.shellPosY, this.shellPosZ);
            if (oriTe instanceof TileEntityDualVertical && te instanceof TileEntityDualVertical) {
                TileEntityDualVertical originShell = (TileEntityDualVertical) oriTe;
                TileEntityDualVertical targetShell = (TileEntityDualVertical) te;
                if (originShell.getPlayerName()
                    .equalsIgnoreCase(player.getCommandSenderName())
                    && targetShell.getPlayerName()
                        .equalsIgnoreCase(player.getCommandSenderName())) {
                    if (targetShell instanceof TileEntityShellConstructor) {
                        TileEntityShellConstructor sc = (TileEntityShellConstructor) targetShell;
                        if (sc.constructionProgress < Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                            ShellHandler.updatePlayerOfShells(player, null, true);
                            return;
                        }
                    }

                    if (targetShell instanceof TileEntityShellStorage) {
                        TileEntityShellStorage ss = (TileEntityShellStorage) targetShell;
                        if (!ss.syncing) {
                            ShellHandler.updatePlayerOfShells(player, null, true);
                            return;
                        }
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
                        worldOri.markBlockForUpdate(ss.xCoord, ss.yCoord, ss.zCoord);
                        worldOri.markBlockForUpdate(ss.xCoord, ss.yCoord + 1, ss.zCoord);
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
                    targetShell.resyncPlayer = 120;
                    originShell.canSavePlayer = -1;
                    targetShell.resyncOrigin = originShell;
                    ShellHandler.syncInProgress.put(player.getCommandSenderName(), targetShell);
                    MinecraftForge.EVENT_BUS.post(
                        new SyncStartEvent(
                            player,
                            originShell.getPlayerNBT(),
                            targetShell.getPlayerNBT(),
                            targetShell.xCoord,
                            targetShell.yCoord,
                            targetShell.zCoord));
                    PacketHandler.sendToAll(Sync.channels, new PacketPlayerDeath(player.getCommandSenderName(), false));
                    valid = true;
                }
            }
        }

        if (!valid) {
            ShellHandler.updatePlayerOfShells(player, null, true);
        }
    }
}
