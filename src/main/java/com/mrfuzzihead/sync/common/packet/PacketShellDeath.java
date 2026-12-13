package com.mrfuzzihead.sync.common.packet;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;

import com.mrfuzzihead.sync.client.entity.EntityShellDestruction;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketShellDeath extends AbstractPacket {

    public int xCoord;
    public int yCoord;
    public int zCoord;
    public int face;

    public PacketShellDeath() {}

    public PacketShellDeath(int xCoord, int yCoord, int zCoord, int face) {
        this.xCoord = xCoord;
        this.yCoord = yCoord;
        this.zCoord = zCoord;
        this.face = face;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        buffer.writeInt(this.xCoord);
        buffer.writeInt(this.yCoord);
        buffer.writeInt(this.zCoord);
        buffer.writeInt(this.face);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        this.xCoord = buffer.readInt();
        this.yCoord = buffer.readInt();
        this.zCoord = buffer.readInt();
        this.face = buffer.readInt();
    }

    public void execute(Side side, EntityPlayer player) {
        this.handleClient();
    }

    @SideOnly(Side.CLIENT)
    public void handleClient() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld.blockExists(this.xCoord, this.yCoord, this.zCoord)) {
            TileEntity te = mc.theWorld.getTileEntity(this.xCoord, this.yCoord, this.zCoord);
            if (te instanceof TileEntityDualVertical) {
                EntityShellDestruction sd = new EntityShellDestruction(
                    mc.theWorld,
                    (this.face - 2) * 90.0F,
                    (this.face - 2) * 90.0F,
                    0.0F,
                    0.0F,
                    0.0F,
                    ((TileEntityDualVertical) te).locationSkin);
                sd.setLocationAndAngles(this.xCoord + 0.5, this.yCoord, this.zCoord + 0.5, 0.0F, 0.0F);
                mc.theWorld.spawnEntityInWorld(sd);
            }
        }
    }
}
