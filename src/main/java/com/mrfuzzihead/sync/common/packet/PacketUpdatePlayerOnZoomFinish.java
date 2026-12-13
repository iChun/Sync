package com.mrfuzzihead.sync.common.packet;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import com.mrfuzzihead.sync.common.shell.ShellHandler;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketUpdatePlayerOnZoomFinish extends AbstractPacket {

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
        player.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, this.rotationPitch);
        FMLCommonHandler.instance()
            .getMinecraftServerInstance()
            .getConfigurationManager()
            .syncPlayerInventory((EntityPlayerMP) player);
        ShellHandler.updatePlayerOfShells(player, null, true);
    }
}
