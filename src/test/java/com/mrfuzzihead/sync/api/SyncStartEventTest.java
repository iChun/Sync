package com.mrfuzzihead.sync.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.Before;
import org.junit.Test;

/**
 * Unit tests for the API event fired when a sync is started, verifying payload identity and event wiring.
 */
public class SyncStartEventTest {

    private EntityPlayer player;
    private NBTTagCompound previousTag;
    private NBTTagCompound nextTag;
    private SyncStartEvent event;

    @Before
    public void setUp() {
        player = mock(EntityPlayer.class);
        previousTag = new NBTTagCompound();
        previousTag.setString("name", "old");
        nextTag = new NBTTagCompound();
        nextTag.setString("name", "new");

        event = new SyncStartEvent(player, previousTag, nextTag, 12, 65, -30);
    }

    @Test
    public void constructorStoresPlayerTags() {
        assertSame(previousTag, event.prevPlayerTag);
        assertSame(nextTag, event.nextPlayerTag);
        assertEquals("old", event.prevPlayerTag.getString("name"));
        assertEquals("new", event.nextPlayerTag.getString("name"));
    }

    @Test
    public void constructorStoresCoordinates() {
        assertEquals(12, event.x);
        assertEquals(65, event.y);
        assertEquals(-30, event.z);
    }

    @Test
    public void eventIsPlayerEventBoundToThePlayer() {
        assertTrue(event instanceof PlayerEvent);
        assertSame(player, event.entityPlayer);
        assertSame(player, event.entity);
    }
}
