package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.entity.passive.EntityPig;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import ichun.common.core.config.Config;

/**
 * Regression pins for {@link TileEntityDualVertical#powerAmount()}: the neighbour ring contents, the per world tick
 * lookup cache and the fact that {@code powerOutput()} itself is always read live.
 */
public class TileEntityDualVerticalPowerTest {

    /** Minimal concrete subclass; exposes the stored RF/power contributions the base class keeps protected. */
    private static class TestDualVertical extends TileEntityDualVertical {

        void setPowReceived(int value) {
            this.powReceived = value;
        }

        void setRfIntake(int value) {
            this.rfIntake = value;
        }

        @Override
        public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(ForgeDirection from, int maxExtract, boolean doExtract) {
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

    private java.util.Map<Class<? extends net.minecraft.entity.EntityLiving>, Integer> previousTreadmillEntityMap;

    private World world;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousTreadmillEntityMap = new java.util.HashMap<Class<? extends net.minecraft.entity.EntityLiving>, Integer>(
            Sync.treadmillEntityHashMap);
        Sync.config = mock(Config.class);
        Sync.treadmillEntityHashMap.clear();
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        this.world = mock(World.class);
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.treadmillEntityHashMap.clear();
        if (this.previousTreadmillEntityMap != null) {
            Sync.treadmillEntityHashMap.putAll(this.previousTreadmillEntityMap);
        }
    }

    private TestDualVertical createTile(int x, int y, int z) {
        TestDualVertical tile = new TestDualVertical();
        tile.setWorldObj(this.world);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        return tile;
    }

    private TileEntityTreadmill createTreadmill(int x, int y, int z, int timeRunning) {
        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.setWorldObj(this.world);
        treadmill.xCoord = x;
        treadmill.yCoord = y;
        treadmill.zCoord = z;
        treadmill.latchedEnt = new EntityPig(null);
        treadmill.timeRunning = timeRunning;
        return treadmill;
    }

    /** Serves the given tile entities by coordinate and null everywhere else, like an empty world. */
    private void stubRingContents(Map<String, TileEntity> contents) {
        when(this.world.getTileEntity(anyInt(), anyInt(), anyInt())).thenAnswer(invocation -> {
            int x = ((Integer) invocation.getArgument(0)).intValue();
            int y = ((Integer) invocation.getArgument(1)).intValue();
            int z = ((Integer) invocation.getArgument(2)).intValue();
            return contents.get(key(x, y, z));
        });
    }

    private static String key(int x, int y, int z) {
        return x + ":" + y + ":" + z;
    }

    @Test
    public void powerAmountIsComputedFromTheNeighbourTreadmills() {
        TestDualVertical tile = createTile(10, 64, 10);
        Map<String, TileEntity> ring = new HashMap<String, TileEntity>();
        // Pig power is 2; the run bonus adds up to 2 more at 100 % progress.
        ring.put(key(9, 64, 9), createTreadmill(9, 64, 9, 0));
        ring.put(key(11, 64, 11), createTreadmill(11, 64, 11, 12000));
        // Back halves never contribute, even when they are latched to a five-power mob.
        TileEntityTreadmill backHalf = createTreadmill(10, 64, 9, 0);
        backHalf.back = true;
        ring.put(key(10, 64, 9), backHalf);
        stubRingContents(ring);

        assertEquals(6.0F, tile.powerAmount(), 0.0001F);
    }

    @Test
    public void powerAmountCachesTheNeighbourScanWithinOneTick() {
        TestDualVertical tile = createTile(10, 64, 10);
        when(this.world.getTotalWorldTime()).thenReturn(0L);

        tile.powerAmount();
        tile.powerAmount();
        tile.powerAmount();

        verify(this.world, times(8)).getTileEntity(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void powerAmountRefreshesWhenTheWorldTickAdvances() {
        TestDualVertical tile = createTile(10, 64, 10);
        when(this.world.getTotalWorldTime()).thenReturn(0L);

        tile.powerAmount();
        verify(this.world, times(8)).getTileEntity(anyInt(), anyInt(), anyInt());

        when(this.world.getTotalWorldTime()).thenReturn(1L);
        tile.powerAmount();

        verify(this.world, times(16)).getTileEntity(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void powerAmountStillReflectsLivePowerOutput() {
        TestDualVertical tile = createTile(10, 64, 10);
        TileEntityTreadmill treadmill = createTreadmill(9, 64, 9, 0);
        Map<String, TileEntity> ring = new HashMap<String, TileEntity>();
        ring.put(key(9, 64, 9), treadmill);
        stubRingContents(ring);
        when(this.world.getTotalWorldTime()).thenReturn(0L);

        assertEquals(2.0F, tile.powerAmount(), 0.0001F);

        treadmill.timeRunning = 12000;

        assertEquals("powerOutput() must be summed live, not cached", 4.0F, tile.powerAmount(), 0.0001F);
    }

    @Test
    public void powerAmountIncludesPowReceivedAndRfIntake() {
        TestDualVertical tile = createTile(10, 64, 10);
        tile.setPowReceived(7);
        tile.setRfIntake(3);
        when(this.world.getTotalWorldTime()).thenReturn(0L);

        this.world.isRemote = false;
        assertEquals(7.0F, tile.powerAmount(), 0.0001F);

        this.world.isRemote = true;
        assertEquals(3.0F, tile.powerAmount(), 0.0001F);
    }

    @Test
    public void powerAmountWithoutAWorldKeepsTheServerContribution() {
        TestDualVertical tile = new TestDualVertical();
        tile.setPowReceived(5);

        assertEquals(5.0F, tile.powerAmount(), 0.0001F);
    }

    @Test
    public void powerAmountHandlesAFullRingOfEightTreadmills() {
        TestDualVertical tile = createTile(10, 64, 10);
        Map<String, TileEntity> ring = new HashMap<String, TileEntity>();
        for (int x = 9; x <= 11; x++) {
            for (int z = 9; z <= 11; z++) {
                if (x != 10 || z != 10) {
                    ring.put(key(x, 64, z), createTreadmill(x, 64, z, 0));
                }
            }
        }
        stubRingContents(ring);
        when(this.world.getTotalWorldTime()).thenReturn(0L);

        assertEquals(16.0F, tile.powerAmount(), 0.0001F);
    }

    @Test
    public void powerAmountOnlyReadsTheEightRingPositions() {
        TestDualVertical tile = createTile(10, 64, 10);
        when(this.world.getTotalWorldTime()).thenReturn(0L);

        tile.powerAmount();

        for (int x = 9; x <= 11; x++) {
            for (int z = 9; z <= 11; z++) {
                if (x == 10 && z == 10) {
                    verify(this.world, times(0)).getTileEntity(10, 64, 10);
                } else {
                    verify(this.world, times(1)).getTileEntity(x, 64, z);
                }
            }
        }
    }
}
