package com.mrfuzzihead.sync.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.eventhandler.Cancelable;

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
        // The event keeps copies, so the tags hold the same data but are not the source instances.
        assertNotSame(previousTag, event.prevPlayerTag);
        assertNotSame(nextTag, event.nextPlayerTag);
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

    private static void setWorldProvider(World world, WorldProvider provider) {
        try {
            java.lang.reflect.Field field = World.class.getField("provider");
            field.setAccessible(true);
            field.set(world, provider);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to set the world provider", e);
        }
    }

    @Test
    public void syncStartEventIsCancelableAndExposesTheShell() {
        assertTrue(SyncStartEvent.class.isAnnotationPresent(Cancelable.class));

        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        World world = mock(World.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = -1;
        setWorldProvider(world, provider);
        when(shell.getWorldObj()).thenReturn(world);

        SyncStartEvent withShell = new SyncStartEvent(player, shell, previousTag, nextTag, 4, 5, 6);

        assertSame(shell, withShell.getShell());
        assertEquals(-1, withShell.getTargetDimension());
        assertEquals(4, withShell.x);
        assertEquals(5, withShell.y);
        assertEquals(6, withShell.z);
        assertEquals("old", withShell.prevPlayerTag.getString("name"));
    }

    @Test
    public void syncStartEventWithAShellMissingItsWorldReportsDimensionZero() {
        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        when(shell.getWorldObj()).thenReturn(null);

        SyncStartEvent withShell = new SyncStartEvent(player, shell, previousTag, nextTag, 4, 5, 6);

        assertEquals(0, withShell.getTargetDimension());
    }

    @Test
    public void syncStartEventWithAWorldMissingItsProviderReportsDimensionZero() {
        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        World world = mock(World.class);
        setWorldProvider(world, null);
        when(shell.getWorldObj()).thenReturn(world);

        SyncStartEvent withShell = new SyncStartEvent(player, shell, previousTag, nextTag, 4, 5, 6);

        assertEquals(0, withShell.getTargetDimension());
    }

    @Test
    public void syncStartEventWithoutAShellReportsDimensionZero() {
        assertNull(event.getShell());
        assertEquals(0, event.getTargetDimension());
    }

    @Test
    public void syncStartEventCopiesThePlayerTags() {
        SyncStartEvent copy = new SyncStartEvent(player, previousTag, nextTag, 0, 0, 0);

        previousTag.setString("name", "mutated-old");
        nextTag.setString("name", "mutated-new");
        copy.prevPlayerTag.setString("name", "event-old");
        copy.nextPlayerTag.setString("name", "event-new");

        assertEquals("mutated-old", previousTag.getString("name"));
        assertEquals("mutated-new", nextTag.getString("name"));
        assertEquals("event-old", copy.prevPlayerTag.getString("name"));
        assertEquals("event-new", copy.nextPlayerTag.getString("name"));
        assertNotSame(previousTag, copy.prevPlayerTag);
        assertNotSame(nextTag, copy.nextPlayerTag);
    }

    @Test
    public void syncStartEventCopiesNullTagsIntoEmptyCompounds() {
        SyncStartEvent withNulls = new SyncStartEvent(player, null, null, 0, 0, 0);

        assertTrue(withNulls.prevPlayerTag instanceof NBTTagCompound);
        assertTrue(withNulls.nextPlayerTag instanceof NBTTagCompound);
        assertTrue(withNulls.prevPlayerTag.hasNoTags());
        assertTrue(withNulls.nextPlayerTag.hasNoTags());
    }
}
