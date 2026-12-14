package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketBuf;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketBufTest {

    @Test
    public void writePosEmitsXThenYThenZInTwelveBytes() {
        ByteBuf buffer = Unpooled.buffer();

        PacketBuf.writePos(buffer, 1, 2, 3);

        assertEquals(12, buffer.readableBytes());
        assertEquals(12, buffer.writerIndex());
        assertEquals(0, buffer.readerIndex());
        assertEquals(1, buffer.readInt());
        assertEquals(2, buffer.readInt());
        assertEquals(3, buffer.readInt());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void readPosReturnsTheSameValues() {
        ByteBuf buffer = Unpooled.buffer();
        PacketBuf.writePos(buffer, 10, 64, -30);

        PacketBuf.Pos pos = PacketBuf.readPos(buffer);

        assertEquals(10, pos.x);
        assertEquals(64, pos.y);
        assertEquals(-30, pos.z);
        assertEquals(12, buffer.readerIndex());
        assertEquals(0, buffer.readableBytes());
        assertEquals("Pos[10, 64, -30]", pos.toString());
    }

    @Test
    public void negativeAndExtremeCoordinatesRoundTrip() {
        int[][] cases = { { -512, -1, -7 }, { Integer.MIN_VALUE, Integer.MAX_VALUE, 0 },
            { Integer.MAX_VALUE, Integer.MIN_VALUE, -1 } };

        for (int[] coordinates : cases) {
            ByteBuf buffer = Unpooled.buffer();
            PacketBuf.writePos(buffer, coordinates[0], coordinates[1], coordinates[2]);

            PacketBuf.Pos pos = PacketBuf.readPos(buffer);

            assertEquals(coordinates[0], pos.x);
            assertEquals(coordinates[1], pos.y);
            assertEquals(coordinates[2], pos.z);
            assertEquals(0, buffer.readableBytes());
        }
    }

    @Test
    public void writerAndReaderPointersAdvanceByTwelve() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(99);
        int writerBefore = buffer.writerIndex();

        PacketBuf.writePos(buffer, 5, 6, 7);

        assertEquals(writerBefore + 12, buffer.writerIndex());
        assertEquals(0, buffer.readerIndex());
        assertEquals(99, buffer.readInt());
        int readerBefore = buffer.readerIndex();

        PacketBuf.readPos(buffer);

        assertEquals(readerBefore + 12, buffer.readerIndex());
    }
}
