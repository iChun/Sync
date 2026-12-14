package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.client.core.SyncConfirmation;
import com.mrfuzzihead.sync.common.packet.PacketSyncConfirm;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketSyncConfirmTest extends PacketTestSupport {

    private MockedStatic<Minecraft> minecraftStatic;

    @Before
    public void setUp() {
        SyncConfirmation.clear();
    }

    @After
    public void tearDown() {
        SyncConfirmation.clear();
        if (minecraftStatic != null) {
            minecraftStatic.close();
            minecraftStatic = null;
        }
    }

    @Test
    public void roundTripsPositionAndDimension() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketSyncConfirm(1, 64, -30, -1).writeTo(buffer, Side.CLIENT);
        assertEquals(16, buffer.readableBytes());

        PacketSyncConfirm decoded = new PacketSyncConfirm();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        assertEquals(1, decoded.x);
        assertEquals(64, decoded.y);
        assertEquals(-30, decoded.z);
        assertEquals(-1, decoded.dim);
    }

    @Test
    public void executeIgnoresTheServerSideAndHandlesTheClientSide() {
        SyncConfirmation.clear();
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        Minecraft mc = mock(Minecraft.class);
        setField(mc, "thePlayer", player);
        minecraftStatic = Mockito.mockStatic(Minecraft.class);
        minecraftStatic.when(Minecraft::getMinecraft)
            .thenReturn(mc);

        new PacketSyncConfirm(4, 5, 6, 1).execute(Side.SERVER, null);
        verify(player, Mockito.never()).addChatMessage(Mockito.any(ChatComponentTranslation.class));
        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, System.currentTimeMillis()));

        new PacketSyncConfirm(4, 5, 6, 1).execute(Side.CLIENT, null);
        verify(player).addChatMessage(Mockito.any(ChatComponentTranslation.class));
        assertTrue(SyncConfirmation.consume(4, 5, 6, 1, System.currentTimeMillis()));
    }

    @Test
    public void handleClientWithoutAPlayerStillArmsConfirmation() {
        Minecraft mc = mock(Minecraft.class);
        minecraftStatic = Mockito.mockStatic(Minecraft.class);
        minecraftStatic.when(Minecraft::getMinecraft)
            .thenReturn(mc);

        new PacketSyncConfirm(7, 8, 9, 0).handleClient();

        assertTrue(SyncConfirmation.consume(7, 8, 9, 0, System.currentTimeMillis()));
    }

    @Test
    public void handleClientArmsConfirmationAndShowsPrompt() {
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        Minecraft mc = mock(Minecraft.class);
        setField(mc, "thePlayer", player);
        minecraftStatic = Mockito.mockStatic(Minecraft.class);
        minecraftStatic.when(Minecraft::getMinecraft)
            .thenReturn(mc);

        new PacketSyncConfirm(4, 5, 6, 1).handleClient();

        ArgumentCaptor<ChatComponentTranslation> message = ArgumentCaptor.forClass(ChatComponentTranslation.class);
        verify(player).addChatMessage(message.capture());
        assertEquals(
            "chat.sync.confirmChunkUnloaded",
            message.getValue()
                .getKey());

        long now = System.currentTimeMillis();
        assertTrue(SyncConfirmation.consume(4, 5, 6, 1, now));
        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, now));
    }
}
