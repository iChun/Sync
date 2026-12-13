package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketPlayerEnterStorageTest extends PacketTestSupport {

    @Test
    public void roundTripsCoordinates() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketPlayerEnterStorage(12, 64, -30).writeTo(buffer, Side.CLIENT);
        assertEquals(12, buffer.readableBytes());

        PacketPlayerEnterStorage decoded = new PacketPlayerEnterStorage();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(12, decoded.x);
        assertEquals(64, decoded.y);
        assertEquals(-30, decoded.z);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsExtremeCoordinates() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketPlayerEnterStorage(Integer.MIN_VALUE, 0, Integer.MAX_VALUE).writeTo(buffer, Side.CLIENT);

        PacketPlayerEnterStorage decoded = new PacketPlayerEnterStorage();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(Integer.MIN_VALUE, decoded.x);
        assertEquals(0, decoded.y);
        assertEquals(Integer.MAX_VALUE, decoded.z);
    }
}
