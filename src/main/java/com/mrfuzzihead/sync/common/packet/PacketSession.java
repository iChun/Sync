package com.mrfuzzihead.sync.common.packet;

import net.minecraft.entity.player.EntityPlayer;

import com.mrfuzzihead.sync.common.Sync;

import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketSession extends AbstractPacket {

    public void writeTo(ByteBuf buffer, Side side) {
        buffer.writeInt(Sync.config.getSessionInt("shellConstructionPowerRequirement"));
        buffer.writeInt(Sync.config.getSessionInt("allowCrossDimensional"));
        buffer.writeInt(Sync.config.getSessionInt("overrideDeathIfThereAreAvailableShells"));
        buffer.writeInt(Sync.config.getSessionInt("hardMode"));
    }

    public void readFrom(ByteBuf buffer, Side side) {
        Sync.config.updateSession("shellConstructionPowerRequirement", buffer.readInt());
        Sync.config.updateSession("allowCrossDimensional", buffer.readInt());
        Sync.config.updateSession("overrideDeathIfThereAreAvailableShells", buffer.readInt());
        Sync.config.updateSession("hardMode", buffer.readInt());
    }

    public void execute(Side side, EntityPlayer player) {
        Sync.mapHardmodeRecipe();
    }
}
