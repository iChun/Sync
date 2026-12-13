package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketPlayerDeathTest extends PacketTestSupport {

    @Test
    public void roundTripsNameAndDeathAnimationFlag() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketPlayerDeath("Alice", true).writeTo(buffer, Side.CLIENT);

        PacketPlayerDeath decoded = new PacketPlayerDeath();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals("Alice", decoded.playerName);
        assertTrue(decoded.doDeathAnim);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsDisabledDeathAnimation() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketPlayerDeath("Bob", false).writeTo(buffer, Side.CLIENT);

        PacketPlayerDeath decoded = new PacketPlayerDeath();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals("Bob", decoded.playerName);
        assertFalse(decoded.doDeathAnim);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsEmptyName() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketPlayerDeath("", false).writeTo(buffer, Side.CLIENT);

        PacketPlayerDeath decoded = new PacketPlayerDeath();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals("", decoded.playerName);
    }

    @Test
    public void executeWithoutAnimationRefusesPlayerRender() {
        PacketPlayerDeath packet = new PacketPlayerDeath("Alice", false);

        packet.execute(Side.CLIENT, null);

        assertEquals(Integer.valueOf(120), tickHandlerClient.refusePlayerRender.get("Alice"));
    }
}
