package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import ichun.common.core.config.Config;

/**
 * Behavior tests for the shared dual vertical base tile entity: defaults, null tolerant accessors, reset and
 * NBT persistence (including the intentional blanks written while a player is being saved).
 */
public class TileEntityDualVerticalTest {

    /** Minimal concrete subclass; the base class leaves the CoFH energy contract to its subclasses. */
    private static class TestDualVertical extends TileEntityDualVertical {

        @Override
        public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored(ForgeDirection from) {
            return 0;
        }

        @Override
        public int getMaxEnergyStored(ForgeDirection from) {
            return 0;
        }

        @Override
        public boolean canConnectEnergy(ForgeDirection from) {
            return true;
        }
    }

    private Config previousConfig;

    private Logger previousLogger;

    private Config config;

    private World world;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousLogger = Sync.logger;
        this.config = mock(Config.class);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);
        when(this.config.getInt("shellStoragePowerRequirement")).thenReturn(0);
        Sync.config = this.config;
        Sync.logger = mock(Logger.class);
        this.world = mock(World.class);
        registerTileEntityMapping();
    }

    private void registerTileEntityMapping() {
        try {
            TileEntity.addMapping(TestDualVertical.class, "Sync_TestDualVertical");
        } catch (IllegalArgumentException ignored) {
            // Another suite already registered this tile entity under the same id; the mapping is module wide.
        }
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.logger = this.previousLogger;
    }

    private TestDualVertical createTile(int x, int y, int z) {
        TestDualVertical tile = new TestDualVertical();
        tile.setWorldObj(this.world);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        return tile;
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to set field " + name, e);
        }
    }

    private static int getIntField(Object target, String name) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read field " + name, e);
        }
    }

    private static NBTTagCompound getTagField(Object target, String name) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField(name);
            field.setAccessible(true);
            return (NBTTagCompound) field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read field " + name, e);
        }
    }

    @Test
    public void constructorUsesNeutralDefaults() {
        TestDualVertical tile = new TestDualVertical();

        assertEquals(0, tile.face);
        assertFalse(tile.top);
        assertFalse(tile.vacating);
        assertFalse(tile.isHomeUnit);
        assertFalse(tile.resync);
        assertEquals(0, getIntField(tile, "powReceived"));
        assertEquals(0, getIntField(tile, "rfIntake"));
        assertNotNull(getTagField(tile, "playerNBT"));
        assertTrue(getTagField(tile, "playerNBT").hasNoTags());
        assertEquals(0, tile.resyncPlayer);
        assertEquals(0, tile.canSavePlayer);
        assertNull(tile.pair);
        assertNull(tile.resyncOrigin);
        assertEquals("", tile.getPlayerName());
        assertEquals("", tile.getName());
    }

    @Test
    public void setupStoresPairTopAndFace() {
        TestDualVertical bottom = createTile(1, 64, 1);
        TestDualVertical top = createTile(1, 65, 1);

        top.setup(bottom, true, 3);

        assertSame(bottom, top.pair);
        assertTrue(top.top);
        assertEquals(3, top.face);
        assertFalse(bottom.top);
    }

    @Test
    public void setPlayerNameTreatsNullAsEmpty() {
        TestDualVertical tile = createTile(0, 0, 0);

        tile.setPlayerName("Alice");
        assertEquals("Alice", tile.getPlayerName());

        tile.setPlayerName(null);
        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void setNameTreatsNullAsEmpty() {
        TestDualVertical tile = createTile(0, 0, 0);

        tile.setName("Storage Unit");
        assertEquals("Storage Unit", tile.getName());

        tile.setName(null);
        assertEquals("", tile.getName());
    }

    @Test
    public void setPlayerNbtTreatsNullAsEmptyTag() {
        TestDualVertical tile = createTile(0, 0, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Inventory", "data");

        tile.setPlayerNBT(tag);
        assertSame(tag, tile.getPlayerNBT());

        tile.setPlayerNBT(null);
        assertNotNull(tile.getPlayerNBT());
        assertTrue(
            tile.getPlayerNBT()
                .hasNoTags());
    }

    @Test
    public void accessorsRepairExternallyNulledFields() {
        TestDualVertical tile = createTile(0, 0, 0);
        setField(tile, "playerName", null);
        setField(tile, "name", null);
        setField(tile, "playerNBT", null);

        assertEquals("", tile.getPlayerName());
        assertEquals("", tile.getName());
        assertNotNull(tile.getPlayerNBT());
        assertTrue(
            tile.getPlayerNBT()
                .hasNoTags());
    }

    @Test
    public void resetClearsPlayerState() {
        TestDualVertical tile = createTile(0, 0, 0);
        TestDualVertical origin = createTile(0, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Inventory", "data");
        tile.setPlayerName("Alice");
        tile.setPlayerNBT(tag);
        tile.resyncOrigin = origin;

        tile.reset();

        assertEquals("", tile.getPlayerName());
        assertTrue(
            tile.getPlayerNBT()
                .hasNoTags());
        assertNull(tile.resyncOrigin);
    }

    @Test
    public void writeAndReadFromNbtRoundTripsState() {
        TestDualVertical tile = createTile(4, 65, -7);
        tile.top = true;
        tile.face = 2;
        tile.vacating = true;
        tile.isHomeUnit = true;
        tile.setPlayerName("Alice");
        tile.setName("Home");
        setField(tile, "rfIntake", 321);
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        playerNbt.setInteger("XpLevel", 12);
        tile.setPlayerNBT(playerNbt);

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TestDualVertical loaded = new TestDualVertical();
        loaded.readFromNBT(tag);

        assertTrue(loaded.top);
        assertEquals(2, loaded.face);
        assertTrue(loaded.vacating);
        assertTrue(loaded.isHomeUnit);
        assertEquals("Alice", loaded.getPlayerName());
        assertEquals("Home", loaded.getName());
        assertEquals(321, getIntField(loaded, "rfIntake"));
        assertEquals(
            "kept",
            loaded.getPlayerNBT()
                .getString("Inventory"));
        assertEquals(
            12,
            loaded.getPlayerNBT()
                .getInteger("XpLevel"));
        assertTrue("reading NBT must request a resync", loaded.resync);
        assertEquals(4, loaded.xCoord);
        assertEquals(65, loaded.yCoord);
        assertEquals(-7, loaded.zCoord);
    }

    @Test
    public void writeToNbtBlanksPlayerDataWhileSaving() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.setName("Home");
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);
        tile.canSavePlayer = 5;

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        assertEquals("", tag.getString("playerName"));
        assertTrue(
            tag.getCompoundTag("playerNBT")
                .hasNoTags());
        assertEquals("labels are still saved", "Home", tag.getString("name"));
    }

    @Test
    public void getBuildProgressIsZeroWithoutPlayerAndConfigValueOtherwise() {
        TestDualVertical tile = createTile(0, 0, 0);

        assertEquals(0.0F, tile.getBuildProgress(), 0.0F);

        tile.setPlayerName("Alice");
        assertEquals(48000.0F, tile.getBuildProgress(), 0.0F);
    }
}
