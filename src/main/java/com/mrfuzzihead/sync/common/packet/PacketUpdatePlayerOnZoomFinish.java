package com.mrfuzzihead.sync.common.packet;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketUpdatePlayerOnZoomFinish extends AbstractPacket {

    // Retained for wire compatibility only. The server never trusts these values: the arrival position is taken from
    // the origin shell recorded in ShellHandler.syncInProgress, so a modified client cannot choose where it lands.
    public double posX;
    public double posY;
    public double posZ;
    public float rotationYaw;
    public float rotationPitch;

    public PacketUpdatePlayerOnZoomFinish() {}

    public PacketUpdatePlayerOnZoomFinish(double posX, double posY, double posZ, float rotationYaw,
        float rotationPitch) {
        this.posX = posX;
        this.posY = posY;
        this.posZ = posZ;
        this.rotationYaw = rotationYaw;
        this.rotationPitch = rotationPitch;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        buffer.writeDouble(this.posX);
        buffer.writeDouble(this.posY);
        buffer.writeDouble(this.posZ);
        buffer.writeFloat(this.rotationYaw);
        buffer.writeFloat(this.rotationPitch);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        this.posX = buffer.readDouble();
        this.posY = buffer.readDouble();
        this.posZ = buffer.readDouble();
        this.rotationYaw = buffer.readFloat();
        this.rotationPitch = buffer.readFloat();
    }

    public void execute(Side side, EntityPlayer player) {
        // iChunUtil executes packets on the netty thread; the queue moves the world writes to the server tick.
        if (side == Side.SERVER) {
            ServerTaskQueue.enqueue(() -> executeOnServer(player));
        }
        // This packet is server-bound only, so the client branch is deliberately inert.
    }

    private void executeOnServer(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }

        // An unsolicited packet (no sync in progress for this player) must be a complete no-op.
        TileEntityDualVertical target = ShellHandler.syncInProgress.get(player.getCommandSenderName());
        if (target == null) {
            return;
        }

        TileEntityDualVertical origin = target.resyncOrigin;
        if (origin != null && origin.getWorldObj() != null) {
            // The origin shell is authoritative; the packet coordinates are deliberately ignored.
            player.setLocationAndAngles(
                origin.xCoord + 0.5D,
                origin.yCoord,
                origin.zCoord + 0.5D,
                TileEntityDualVertical.facingYaw(origin.face),
                0.0F);
            player.fallDistance = 0.0F;
        }
        // When resyncOrigin is null (death sync), the target tile entity's own resync tick performs the teleport.

        FMLCommonHandler.instance()
            .getMinecraftServerInstance()
            .getConfigurationManager()
            .syncPlayerInventory((EntityPlayerMP) player);
        ShellHandler.updatePlayerOfShells(player, null, true);
    }
}
