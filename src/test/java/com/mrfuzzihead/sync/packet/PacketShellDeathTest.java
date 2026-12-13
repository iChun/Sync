package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketShellDeath;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketShellDeathTest extends PacketTestSupport {

    @Test
    public void roundTripsPositionAndFace() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketShellDeath(10, 20, 30, 4).writeTo(buffer, Side.CLIENT);
        assertEquals(16, buffer.readableBytes());

        PacketShellDeath decoded = new PacketShellDeath();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(10, decoded.xCoord);
        assertEquals(20, decoded.yCoord);
        assertEquals(30, decoded.zCoord);
        assertEquals(4, decoded.face);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsNegativeCoordinatesAndFace() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketShellDeath(-512, -1, -7, -3).writeTo(buffer, Side.CLIENT);

        PacketShellDeath decoded = new PacketShellDeath();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(-512, decoded.xCoord);
        assertEquals(-1, decoded.yCoord);
        assertEquals(-7, decoded.zCoord);
        assertEquals(-3, decoded.face);
    }

    @Test
    public void defaultConstructorStartsEmpty() {
        PacketShellDeath packet = new PacketShellDeath();

        assertEquals(0, packet.xCoord);
        assertEquals(0, packet.yCoord);
        assertEquals(0, packet.zCoord);
        assertEquals(0, packet.face);
    }
}
