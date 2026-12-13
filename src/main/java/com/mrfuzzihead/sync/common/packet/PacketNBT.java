package com.mrfuzzihead.sync.common.packet;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldSettings.GameType;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketNBT extends AbstractPacket {

    public NBTTagCompound tag;

    public PacketNBT() {}

    public PacketNBT(NBTTagCompound tag) {
        this.tag = tag;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        ByteBufUtils.writeTag(buffer, this.tag);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        this.tag = ByteBufUtils.readTag(buffer);
    }

    public void execute(Side side, EntityPlayer player) {
        this.handleClient();
    }

    @SideOnly(Side.CLIENT)
    public void handleClient() {
        Minecraft mc = Minecraft.getMinecraft();
        mc.thePlayer.readFromNBT(this.tag);
        if (mc.thePlayer.isEntityAlive()) {
            mc.thePlayer.deathTime = 0;
        }

        mc.playerController.setGameType(GameType.getByID(this.tag.getInteger("sync_playerGameMode")));
    }
}
