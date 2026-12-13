package com.mrfuzzihead.sync.common.packet;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketPlayerEnterStorage extends AbstractPacket {

    public int x;
    public int y;
    public int z;

    public PacketPlayerEnterStorage() {}

    public PacketPlayerEnterStorage(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        buffer.writeInt(this.x);
        buffer.writeInt(this.y);
        buffer.writeInt(this.z);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        this.x = buffer.readInt();
        this.y = buffer.readInt();
        this.z = buffer.readInt();
    }

    public void execute(Side side, EntityPlayer player) {
        this.handleClient();
    }

    @SideOnly(Side.CLIENT)
    public void handleClient() {
        Minecraft mc = Minecraft.getMinecraft();
        TileEntity te = mc.theWorld.getTileEntity(this.x, this.y, this.z);
        if (te instanceof TileEntityShellStorage) {
            TileEntityShellStorage ss = (TileEntityShellStorage) te;
            mc.thePlayer.setLocationAndAngles(ss.xCoord + 0.5, ss.yCoord, ss.zCoord + 0.5, (ss.face - 2) * 90.0F, 0.0F);
            Sync.proxy.tickHandlerClient.lockedStorage = ss;
            Sync.proxy.tickHandlerClient.lockTime = 5;
            Sync.proxy.tickHandlerClient.radialShow = true;
            Sync.proxy.tickHandlerClient.radialTime = 3;
            Sync.proxy.tickHandlerClient.radialPlayerYaw = mc.renderViewEntity.rotationYaw;
            Sync.proxy.tickHandlerClient.radialPlayerPitch = mc.renderViewEntity.rotationPitch;
            Sync.proxy.tickHandlerClient.radialDeltaX = Sync.proxy.tickHandlerClient.radialDeltaY = 0.0;
        }
    }
}
