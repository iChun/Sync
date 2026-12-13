package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketZoomCameraTest extends PacketTestSupport {

    @Test
    public void roundTripsEveryField() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(100, 64, -200, 3, 2, true, true).writeTo(buffer, Side.CLIENT);
        assertEquals(22, buffer.readableBytes());

        PacketZoomCamera decoded = new PacketZoomCamera();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(100, tickHandlerClient.zoomX);
        assertEquals(64, tickHandlerClient.zoomY);
        assertEquals(-200, tickHandlerClient.zoomZ);
        assertEquals(3, tickHandlerClient.zoomDimension);
        assertEquals(2, tickHandlerClient.zoomFace);
        assertTrue(tickHandlerClient.zoom);
        assertTrue(tickHandlerClient.zoomDeath);
        assertEquals(60, tickHandlerClient.zoomTimer);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsClearedFlags() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(0, 0, 0, -1, 0, false, false).writeTo(buffer, Side.CLIENT);

        new PacketZoomCamera().readFrom(buffer, Side.CLIENT);

        assertEquals(0, tickHandlerClient.zoomX);
        assertEquals(-1, tickHandlerClient.zoomDimension);
        assertFalse(tickHandlerClient.zoom);
        assertFalse(tickHandlerClient.zoomDeath);
        assertEquals(60, tickHandlerClient.zoomTimer);
    }

    @Test
    public void readFromResetsZoomTimerEvenWhenAlreadyCounting() {
        tickHandlerClient.zoomTimer = 7;
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(1, 2, 3, 0, 1, true, false).writeTo(buffer, Side.CLIENT);

        new PacketZoomCamera().readFrom(buffer, Side.CLIENT);

        assertEquals(60, tickHandlerClient.zoomTimer);
    }

    @Test
    public void executeHasNoSideEffects() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(5, 6, 7, 0, 1, true, false).writeTo(buffer, Side.CLIENT);

        new PacketZoomCamera().execute(Side.CLIENT, null);

        assertEquals(0, tickHandlerClient.zoomTimer);
        assertEquals(0, tickHandlerClient.zoomX);
    }
}
