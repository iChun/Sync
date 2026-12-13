package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketNBT;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketNBTTest extends PacketTestSupport {

    @Test
    public void roundTripsCompoundTag() {
        NBTTagCompound outer = new NBTTagCompound();
        outer.setString("name", "Shell");
        outer.setInteger("sync_playerGameMode", 1);
        outer.setBoolean("flag", true);
        NBTTagCompound inner = new NBTTagCompound();
        inner.setDouble("health", 17.5D);
        outer.setTag("stats", inner);

        ByteBuf buffer = Unpooled.buffer();
        new PacketNBT(outer).writeTo(buffer, Side.CLIENT);
        assertTrue(buffer.readableBytes() > 0);

        PacketNBT decoded = new PacketNBT();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        assertNotNull(decoded.tag);
        assertEquals("Shell", decoded.tag.getString("name"));
        assertEquals(1, decoded.tag.getInteger("sync_playerGameMode"));
        assertTrue(decoded.tag.getBoolean("flag"));
        assertEquals(
            17.5D,
            decoded.tag.getCompoundTag("stats")
                .getDouble("health"),
            0.0D);
    }

    @Test
    public void roundTripsNullTag() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketNBT(null).writeTo(buffer, Side.CLIENT);
        assertEquals(2, buffer.readableBytes());

        PacketNBT decoded = new PacketNBT();
        decoded.readFrom(buffer, Side.CLIENT);

        assertNull(decoded.tag);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsEmptyTag() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketNBT(new NBTTagCompound()).writeTo(buffer, Side.CLIENT);

        PacketNBT decoded = new PacketNBT();
        decoded.readFrom(buffer, Side.CLIENT);

        assertNotNull(decoded.tag);
        assertFalse(decoded.tag.hasKey("Inventory"));
        assertEquals(
            0,
            decoded.tag.func_150296_c()
                .size());
    }

    @Test
    public void defaultConstructorLeavesTagNull() {
        assertNull(new PacketNBT().tag);
    }
}
