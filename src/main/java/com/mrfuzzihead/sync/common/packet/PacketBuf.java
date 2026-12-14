package com.mrfuzzihead.sync.common.packet;

import io.netty.buffer.ByteBuf;

/** Small helpers for reading and writing block positions in packet payloads. */
public final class PacketBuf {

    private PacketBuf() {}

    /** Writes a block position as three ints in x, y, z order. */
    public static void writePos(ByteBuf buffer, int x, int y, int z) {
        buffer.writeInt(x);
        buffer.writeInt(y);
        buffer.writeInt(z);
    }

    /** Reads a block position written by {@link #writePos(ByteBuf, int, int, int)}. */
    public static Pos readPos(ByteBuf buffer) {
        return new Pos(buffer.readInt(), buffer.readInt(), buffer.readInt());
    }

    /** Immutable block position decoded from a packet buffer. */
    public static final class Pos {

        public final int x;
        public final int y;
        public final int z;

        public Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public String toString() {
            return "Pos[" + this.x + ", " + this.y + ", " + this.z + "]";
        }
    }
}
