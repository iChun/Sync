package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.Test;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.core.CommonProxy;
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

        assertEquals(100, decoded.posX);
        assertEquals(64, decoded.posY);
        assertEquals(-200, decoded.posZ);
        assertEquals(3, decoded.dimID);
        assertEquals(2, decoded.zoomFace);
        assertTrue(decoded.zoom);
        assertTrue(decoded.zoomDeath);
        assertEquals(0, buffer.readableBytes());

        assertEquals(0, tickHandlerClient.zoomX);
        assertEquals(0, tickHandlerClient.zoomY);
        assertEquals(0, tickHandlerClient.zoomZ);
        assertEquals(0, tickHandlerClient.zoomDimension);
        assertEquals(0, tickHandlerClient.zoomFace);
        assertFalse(tickHandlerClient.zoom);
        assertFalse(tickHandlerClient.zoomDeath);
        assertEquals(0, tickHandlerClient.zoomTimer);

        decoded.execute(Side.CLIENT, null);

        assertEquals(100, tickHandlerClient.zoomX);
        assertEquals(64, tickHandlerClient.zoomY);
        assertEquals(-200, tickHandlerClient.zoomZ);
        assertEquals(3, tickHandlerClient.zoomDimension);
        assertEquals(2, tickHandlerClient.zoomFace);
        assertTrue(tickHandlerClient.zoom);
        assertTrue(tickHandlerClient.zoomDeath);
        assertEquals(60, tickHandlerClient.zoomTimer);
    }

    @Test
    public void roundTripsClearedFlags() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(0, 0, 0, -1, 0, false, false).writeTo(buffer, Side.CLIENT);
        assertEquals(22, buffer.readableBytes());

        PacketZoomCamera decoded = new PacketZoomCamera();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(0, decoded.posX);
        assertEquals(0, decoded.posY);
        assertEquals(0, decoded.posZ);
        assertEquals(-1, decoded.dimID);
        assertEquals(0, decoded.zoomFace);
        assertFalse(decoded.zoom);
        assertFalse(decoded.zoomDeath);
        assertEquals(0, buffer.readableBytes());
        assertEquals(0, tickHandlerClient.zoomTimer);

        decoded.execute(Side.CLIENT, null);

        assertEquals(0, tickHandlerClient.zoomX);
        assertEquals(0, tickHandlerClient.zoomY);
        assertEquals(0, tickHandlerClient.zoomZ);
        assertEquals(-1, tickHandlerClient.zoomDimension);
        assertEquals(0, tickHandlerClient.zoomFace);
        assertFalse(tickHandlerClient.zoom);
        assertFalse(tickHandlerClient.zoomDeath);
        assertEquals(60, tickHandlerClient.zoomTimer);
    }

    @Test
    public void readFromDoesNotResetTheZoomTimer() {
        tickHandlerClient.zoomTimer = 7;
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(1, 2, 3, 0, 1, true, false).writeTo(buffer, Side.CLIENT);
        assertEquals(22, buffer.readableBytes());

        PacketZoomCamera decoded = new PacketZoomCamera();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(7, tickHandlerClient.zoomTimer);
        assertEquals(0, tickHandlerClient.zoomX);
        assertEquals(0, buffer.readableBytes());

        decoded.execute(Side.CLIENT, null);

        assertEquals(60, tickHandlerClient.zoomTimer);
        assertEquals(1, tickHandlerClient.zoomX);
        assertEquals(2, tickHandlerClient.zoomY);
        assertEquals(3, tickHandlerClient.zoomZ);
    }

    @Test
    public void executeIsInertForTheServerSide() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(5, 6, 7, 0, 1, true, true).writeTo(buffer, Side.CLIENT);
        assertEquals(22, buffer.readableBytes());

        PacketZoomCamera decoded = new PacketZoomCamera();
        decoded.readFrom(buffer, Side.CLIENT);

        decoded.execute(Side.SERVER, null);

        assertEquals(0, tickHandlerClient.zoomX);
        assertEquals(0, tickHandlerClient.zoomY);
        assertEquals(0, tickHandlerClient.zoomZ);
        assertEquals(0, tickHandlerClient.zoomDimension);
        assertEquals(0, tickHandlerClient.zoomFace);
        assertFalse(tickHandlerClient.zoom);
        assertFalse(tickHandlerClient.zoomDeath);
        assertEquals(0, tickHandlerClient.zoomTimer);
    }

    @Test
    public void executeIgnoresThePacketWhenNoTickHandlerIsInstalled() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(5, 6, 7, 0, 1, true, true).writeTo(buffer, Side.CLIENT);

        PacketZoomCamera decoded = new PacketZoomCamera();
        decoded.readFrom(buffer, Side.CLIENT);

        CommonProxy originalProxy = Sync.proxy;
        try {
            CommonProxy proxyWithoutTickHandler = mock(CommonProxy.class);
            proxyWithoutTickHandler.tickHandlerClient = null;
            Sync.proxy = proxyWithoutTickHandler;
            decoded.execute(Side.CLIENT, null);

            Sync.proxy = null;
            decoded.execute(Side.CLIENT, null);
        } finally {
            Sync.proxy = originalProxy;
        }

        assertEquals(0, tickHandlerClient.zoomTimer);
        assertEquals(0, tickHandlerClient.zoomX);
    }

    @Test
    public void writeToStillEmitsTwentyTwoBytes() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketZoomCamera(1, 2, 3, 4, 5, true, false).writeTo(buffer, Side.CLIENT);

        assertEquals(22, buffer.readableBytes());
    }
}
