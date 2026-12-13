package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketUpdatePlayerOnZoomFinish;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketUpdatePlayerOnZoomFinishTest extends PacketTestSupport {

    @Test
    public void roundTripsPositionAndRotation() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketUpdatePlayerOnZoomFinish(1.5D, 64.25D, -300.75D, 90.5F, -45.25F).writeTo(buffer, Side.CLIENT);
        assertEquals(32, buffer.readableBytes());

        PacketUpdatePlayerOnZoomFinish decoded = new PacketUpdatePlayerOnZoomFinish();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(1.5D, decoded.posX, 0.0D);
        assertEquals(64.25D, decoded.posY, 0.0D);
        assertEquals(-300.75D, decoded.posZ, 0.0D);
        assertEquals(90.5F, decoded.rotationYaw, 0.0F);
        assertEquals(-45.25F, decoded.rotationPitch, 0.0F);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsLargeAndZeroValues() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketUpdatePlayerOnZoomFinish(3.0E7D, 0.0D, -3.0E7D, 0.0F, 0.0F).writeTo(buffer, Side.CLIENT);

        PacketUpdatePlayerOnZoomFinish decoded = new PacketUpdatePlayerOnZoomFinish();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(3.0E7D, decoded.posX, 0.0D);
        assertEquals(0.0D, decoded.posY, 0.0D);
        assertEquals(-3.0E7D, decoded.posZ, 0.0D);
        assertEquals(0.0F, decoded.rotationYaw, 0.0F);
        assertEquals(0.0F, decoded.rotationPitch, 0.0F);
    }
}
