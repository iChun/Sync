package com.mrfuzzihead.sync.common.packet;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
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
        PacketBuf.writePos(buffer, this.x, this.y, this.z);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        PacketBuf.Pos pos = PacketBuf.readPos(buffer);
        this.x = pos.x;
        this.y = pos.y;
        this.z = pos.z;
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
            mc.thePlayer.setLocationAndAngles(
                ss.xCoord + 0.5,
                ss.yCoord,
                ss.zCoord + 0.5,
                TileEntityDualVertical.facingYaw(ss.face),
                0.0F);
            if (Sync.proxy.tickHandlerClient.shells.isEmpty()) {
                mc.thePlayer.addChatMessage(new ChatComponentTranslation("chat.sync.radial.empty", new Object[0]));
                return;
            }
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
