package com.mrfuzzihead.sync.common.packet;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;

import com.mrfuzzihead.sync.client.core.SyncConfirmation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

/**
 * Server-to-client prompt sent when a sync request targets an unloaded destination chunk. It arms a short-lived
 * confirmation window on the client so a second sync request to the same target is sent as confirmed.
 */
public class PacketSyncConfirm extends AbstractPacket {

    public int x;
    public int y;
    public int z;
    public int dim;

    public PacketSyncConfirm() {}

    public PacketSyncConfirm(int x, int y, int z, int dim) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dim = dim;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        PacketBuf.writePos(buffer, this.x, this.y, this.z);
        buffer.writeInt(this.dim);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        PacketBuf.Pos pos = PacketBuf.readPos(buffer);
        this.x = pos.x;
        this.y = pos.y;
        this.z = pos.z;
        this.dim = buffer.readInt();
    }

    public void execute(Side side, EntityPlayer player) {
        if (side == Side.CLIENT) {
            handleClient();
        }
    }

    @SideOnly(Side.CLIENT)
    public void handleClient() {
        SyncConfirmation.expect(this.x, this.y, this.z, this.dim, System.currentTimeMillis());
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new ChatComponentTranslation("chat.sync.confirmChunkUnloaded", new Object[0]));
        }
    }
}
