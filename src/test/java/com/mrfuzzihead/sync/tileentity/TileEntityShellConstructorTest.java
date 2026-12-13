package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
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
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;

import ichun.common.core.config.Config;

/**
 * Behavior tests for the shell constructor tile entity: defaults, NBT persistence, reset, power detection, the
 * Redstone Flux intake contract and the construction progress arithmetic driven by {@code updateEntity}.
 */
public class TileEntityShellConstructorTest {

    private Config previousConfig;

    private Logger previousLogger;

    private Config config;

    private World world;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousLogger = Sync.logger;
        this.config = mock(Config.class);
        when(this.config.getInt("ratioRF")).thenReturn(1);
        when(this.config.getInt("shellStoragePowerRequirement")).thenReturn(0);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(100);
        Sync.config = this.config;
        Sync.logger = mock(Logger.class);
        this.world = mock(World.class);
        registerTileEntityMapping();
        // Non zero world time keeps the periodic notification branches out of the update cycle.
        when(this.world.getWorldTime()).thenReturn(1L);
        when(this.world.getTileEntity(anyInt(), anyInt(), anyInt())).thenReturn(null);
        ShellHandler.playerShells.clear();
    }

    private void registerTileEntityMapping() {
        try {
            TileEntity.addMapping(TileEntityShellConstructor.class, "Sync_TileEntityShellConstructor");
        } catch (IllegalArgumentException ignored) {
            // Another suite already registered this tile entity under the same id; the mapping is module wide.
        }
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.logger = this.previousLogger;
        ShellHandler.playerShells.clear();
    }

    private TileEntityShellConstructor createTile(int x, int y, int z) {
        TileEntityShellConstructor tile = new TileEntityShellConstructor();
        tile.setWorldObj(this.world);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        return tile;
    }

    private static void setPowReceived(TileEntityDualVertical tile, int value) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField("powReceived");
            field.setAccessible(true);
            field.setInt(tile, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to set powReceived", e);
        }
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
        TileEntityShellConstructor tile = new TileEntityShellConstructor();

        assertEquals(0.0F, tile.constructionProgress, 0.0F);
        assertEquals(0, tile.doorTime);
        assertEquals(0, tile.rfBuffer);
        assertFalse(tile.doorOpen);
        assertEquals(0.0F, tile.prevPower, 0.0F);
    }

    @Test
    public void writeAndReadFromNbtRoundTripsState() {
        TileEntityShellConstructor tile = createTile(7, 64, -3);
        tile.constructionProgress = 12.5F;
        tile.doorOpen = true;
        tile.setPlayerName("Alice");

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TileEntityShellConstructor loaded = new TileEntityShellConstructor();
        loaded.readFromNBT(tag);

        assertEquals(12.5F, loaded.constructionProgress, 0.0F);
        assertTrue(loaded.doorOpen);
        assertEquals("Alice", loaded.getPlayerName());
        assertTrue(loaded.resync);
        assertEquals(7, loaded.xCoord);
        assertEquals(64, loaded.yCoord);
        assertEquals(-3, loaded.zCoord);
        assertEquals(0, tag.getInteger("doorTime"));
    }

    @Test
    public void resetClearsConstructionProgress() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.constructionProgress = 60.0F;
        tile.setPlayerName("Alice");

        tile.reset();

        assertEquals(0.0F, tile.constructionProgress, 0.0F);
        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void getBuildProgressReportsConstructionProgress() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.constructionProgress = 40.0F;

        assertEquals(40.0F, tile.getBuildProgress(), 0.0F);
    }

    @Test
    public void isPoweredRequiresAPlayerName() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        assertFalse(tile.isPowered());

        tile.setPlayerName("Alice");
        assertTrue(tile.isPowered());

        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;
        top.pair = tile;
        assertTrue("the top half mirrors the bottom half", top.isPowered());
    }

    @Test
    public void receiveEnergyIsRejectedWithoutAPlayer() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);

        assertEquals(0, tile.receiveEnergy(ForgeDirection.UP, 10, false));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyIsCappedAtTwentyFourPerTick() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");

        assertEquals(24, tile.receiveEnergy(ForgeDirection.UP, 500, false));
        assertEquals(24, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyIsClampedToRemainingRequirement() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.constructionProgress = 92.0F;

        assertEquals(
            "only the remaining eight points are accepted",
            8,
            tile.receiveEnergy(ForgeDirection.UP, 24, false));
        assertEquals(8, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyIsRejectedWhenConstructionIsComplete() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.constructionProgress = 100.0F;

        assertEquals(0, tile.receiveEnergy(ForgeDirection.UP, 24, false));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void receiveEnergySimulationDoesNotAccumulate() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");

        assertEquals(10, tile.receiveEnergy(ForgeDirection.UP, 10, true));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void updateEntityAdvancesProgressByReceivedPowerAndClamps() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        // Pre-registering the shell keeps the chunk loader out of the update cycle.
        ShellHandler.playerShells.put("Alice", tile);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals(40.0F, tile.constructionProgress, 0.0F);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals(80.0F, tile.constructionProgress, 0.0F);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals("progress must not exceed the requirement", 100.0F, tile.constructionProgress, 0.0F);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals("a completed shell must stop advancing", 100.0F, tile.constructionProgress, 0.0F);
    }

    @Test
    public void updateEntityDoesNotAdvanceWithoutAPlayer() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        setPowReceived(tile, 40);

        tile.updateEntity();

        assertEquals(0.0F, tile.constructionProgress, 0.0F);
    }

    @Test
    public void energyContractIsReadOnlyAndOnlyFrontHalfConnects() {
        TileEntityShellConstructor bottom = createTile(0, 64, 0);
        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;

        assertEquals(0, bottom.extractEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(0, bottom.getEnergyStored(ForgeDirection.UP));
        assertEquals(0, bottom.getMaxEnergyStored(ForgeDirection.UP));
        assertTrue(bottom.canConnectEnergy(ForgeDirection.UP));
        assertFalse(top.canConnectEnergy(ForgeDirection.UP));
    }

    @Test
    public void energyInfoReportsBufferedIntakeAndPerTickCap() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        setPowReceived(tile, 17);

        assertEquals(17, tile.getInfoEnergyPerTick());
        assertEquals(24, tile.getInfoMaxEnergyPerTick());
        assertEquals(0, tile.getInfoEnergyStored());
        assertEquals(0, tile.getInfoMaxEnergyStored());
    }
}
