package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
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
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import ichun.common.core.config.Config;

/**
 * Behavior tests for the shell storage tile entity: defaults, NBT persistence, reset, power detection and the
 * Redstone Flux intake contract.
 */
public class TileEntityShellStorageTest {

    private Config previousConfig;

    private Logger previousLogger;

    private Config config;

    private World world;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousLogger = Sync.logger;
        this.config = mock(Config.class);
        when(this.config.getInt("ratioRF")).thenReturn(2);
        when(this.config.getInt("shellStoragePowerRequirement")).thenReturn(1000);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);
        Sync.config = this.config;
        Sync.logger = mock(Logger.class);
        this.world = mock(World.class);
        registerTileEntityMapping();
    }

    private void registerTileEntityMapping() {
        try {
            TileEntity.addMapping(TileEntityShellStorage.class, "Sync_TileEntityShellStorage");
        } catch (IllegalArgumentException ignored) {
            // Another suite already registered this tile entity under the same id; the mapping is module wide.
        }
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.logger = this.previousLogger;
    }

    private TileEntityShellStorage createTile(int x, int y, int z) {
        TileEntityShellStorage tile = new TileEntityShellStorage();
        tile.setWorldObj(this.world);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        return tile;
    }

    private static int getPowReceived(TileEntityDualVertical tile) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField("powReceived");
            field.setAccessible(true);
            return field.getInt(tile);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read powReceived", e);
        }
    }

    @Test
    public void constructorUsesNeutralDefaults() {
        TileEntityShellStorage tile = new TileEntityShellStorage();

        assertFalse(tile.occupied);
        assertTrue(tile.hasPower);
        assertEquals(0, tile.occupationTime);
        assertFalse(tile.syncing);
        assertNull(tile.playerInstance);
        assertEquals("", tile.prevPlayerName);
    }

    @Test
    public void writeAndReadFromNbtRoundTripsState() {
        TileEntityShellStorage tile = createTile(2, 64, 9);
        tile.occupied = true;
        tile.syncing = true;
        tile.hasPower = false;
        tile.occupationTime = 33;

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TileEntityShellStorage loaded = new TileEntityShellStorage();
        loaded.readFromNBT(tag);

        assertTrue(loaded.occupied);
        assertTrue("syncing round-trips while no save is pending", loaded.syncing);
        assertFalse(loaded.hasPower);
        assertEquals(33, loaded.occupationTime);
        assertTrue(loaded.resync);
        assertEquals(2, loaded.xCoord);
        assertEquals(64, loaded.yCoord);
        assertEquals(9, loaded.zCoord);
    }

    @Test
    public void writeToNbtBlanksSyncingWhilePlayerIsBeingSaved() {
        TileEntityShellStorage tile = createTile(0, 64, 0);
        tile.syncing = true;
        tile.canSavePlayer = 5;

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        assertFalse(tag.getBoolean("syncing"));
    }

    @Test
    public void resetClearsTransientState() {
        TileEntityShellStorage tile = createTile(0, 64, 0);
        tile.occupied = true;
        tile.occupationTime = 20;
        tile.syncing = true;
        tile.vacating = true;
        tile.playerInstance = mock(net.minecraft.entity.player.EntityPlayer.class);
        tile.prevPlayerName = "Alice";
        tile.setPlayerName("Alice");

        tile.reset();

        assertFalse(tile.occupied);
        assertEquals(0, tile.occupationTime);
        assertFalse(tile.syncing);
        assertFalse(tile.vacating);
        assertNull(tile.playerInstance);
        assertEquals("", tile.prevPlayerName);
        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void isPoweredDelegatesToPairOnTopHalf() {
        TileEntityShellStorage bottom = createTile(0, 64, 0);
        bottom.pair = null;
        bottom.top = false;
        bottom.setPlayerName("");
        assertFalse("an unpowered bottom half is not powered", bottom.isPowered());

        TileEntityShellStorage top = createTile(0, 65, 0);
        top.top = true;
        top.pair = bottom;
        assertFalse("the top half mirrors the bottom half", top.isPowered());

        when(
            this.world.isBlockIndirectlyGettingPowered(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(true);
        assertTrue("the top half mirrors a powered bottom half", top.isPowered());
    }

    @Test
    public void isPoweredWithoutPairReadsRedstoneSignal() {
        TileEntityShellStorage tile = createTile(5, 64, 5);
        when(this.world.isBlockIndirectlyGettingPowered(5, 64, 5)).thenReturn(false);
        when(this.world.isBlockIndirectlyGettingPowered(5, 65, 5)).thenReturn(false);
        assertFalse(tile.isPowered());

        when(this.world.isBlockIndirectlyGettingPowered(5, 64, 5)).thenReturn(true);
        assertTrue("a signal at the bottom block powers the unit", tile.isPowered());

        when(this.world.isBlockIndirectlyGettingPowered(5, 65, 5)).thenReturn(true);
        assertTrue("a signal at the top block powers the unit", tile.isPowered());
    }

    @Test
    public void isPoweredShortCircuitsWhenPowerIsMissing() {
        TileEntityShellStorage tile = createTile(5, 64, 5);
        when(
            this.world.isBlockIndirectlyGettingPowered(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(true);
        tile.hasPower = false;

        assertFalse("redstone does not help while the shell has no stored power", tile.isPowered());
    }

    @Test
    public void receiveEnergyReturnsZeroWhenNoRequirementIsConfigured() {
        when(this.config.getInt("shellStoragePowerRequirement")).thenReturn(0);
        TileEntityShellStorage tile = createTile(0, 64, 0);

        assertEquals(0, tile.receiveEnergy(ForgeDirection.UP, 500, false));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyClampsToRequirementAndScalesByRatio() {
        TileEntityShellStorage tile = createTile(0, 64, 0);

        assertEquals(400, tile.receiveEnergy(ForgeDirection.UP, 400, false));
        assertEquals(800, getPowReceived(tile));

        assertEquals(
            "input above the requirement is clamped",
            1000,
            tile.receiveEnergy(ForgeDirection.UP, 5000, false));
        assertEquals(2800, getPowReceived(tile));
    }

    @Test
    public void receiveEnergySimulationDoesNotAccumulate() {
        TileEntityShellStorage tile = createTile(0, 64, 0);

        assertEquals(300, tile.receiveEnergy(ForgeDirection.UP, 300, true));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void energyContractIsReadOnlyAndOnlyFrontHalfConnects() {
        TileEntityShellStorage bottom = createTile(0, 64, 0);
        TileEntityShellStorage top = createTile(0, 65, 0);
        top.top = true;

        assertEquals(0, bottom.extractEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(0, bottom.getEnergyStored(ForgeDirection.UP));
        assertEquals(0, bottom.getMaxEnergyStored(ForgeDirection.UP));
        assertTrue(bottom.canConnectEnergy(ForgeDirection.UP));
        assertFalse(top.canConnectEnergy(ForgeDirection.UP));
    }
}
