package com.mrfuzzihead.sync.common.packet;

import net.minecraft.entity.player.EntityPlayer;

import com.mrfuzzihead.sync.common.Sync;

import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketClearShellList extends AbstractPacket {

    public void writeTo(ByteBuf buffer, Side side) {}

    public void readFrom(ByteBuf buffer, Side side) {}

    public void execute(Side side, EntityPlayer player) {
        Sync.proxy.tickHandlerClient.shells.clear();
    }
}
