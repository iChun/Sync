package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.shell.ShellState;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketClearShellListTest extends PacketTestSupport {

    @Test
    public void writeToEmitsNoPayload() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketClearShellList().writeTo(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void readFromConsumesNoPayload() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(1234);
        new PacketClearShellList().readFrom(buffer, Side.CLIENT);
        assertEquals(4, buffer.readableBytes());
    }

    @Test
    public void executeClearsEveryClientShell() {
        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));
        tickHandlerClient.shells.add(new ShellState(4, 5, 6, -1));
        assertEquals(2, tickHandlerClient.shells.size());

        new PacketClearShellList().execute(Side.CLIENT, null);

        assertEquals(0, tickHandlerClient.shells.size());
    }
}
