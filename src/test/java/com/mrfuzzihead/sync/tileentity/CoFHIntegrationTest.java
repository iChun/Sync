package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;

import net.minecraft.entity.passive.EntityPig;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cofh.api.energy.EnergyStorage;
import cofh.api.energy.TileEnergyHandler;
import ichun.common.core.config.Config;

/**
 * Integration tests against the real CoFH Core API jar (now on the dev/test runtime classpath): the treadmill feeds RF
 * into a genuine {@link TileEnergyHandler}/{@link EnergyStorage} rather than a Mockito stand-in.
 */
public class CoFHIntegrationTest {

    private static final class TestEnergyHandler extends TileEnergyHandler {

        TestEnergyHandler(int capacity, int maxReceive) {
            this.storage = new EnergyStorage(capacity, maxReceive);
        }

        void setStored(int energy) {
            this.storage.setEnergyStored(energy);
        }
    }

    private Config previousConfig;
    private boolean previousCoFHCore;
    private Integer previousPigPower;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousCoFHCore = Sync.hasCoFHCore;
        this.previousPigPower = Sync.treadmillEntityHashMap.get(EntityPig.class);
        Sync.config = mock(Config.class);
        when(Sync.config.getSessionInt("ratioRF")).thenReturn(2);
        Sync.hasCoFHCore = true;
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.hasCoFHCore = this.previousCoFHCore;
        if (this.previousPigPower == null) {
            Sync.treadmillEntityHashMap.remove(EntityPig.class);
        } else {
            Sync.treadmillEntityHashMap.put(EntityPig.class, this.previousPigPower);
        }
    }

    @Test
    public void treadmillTransfersRfIntoARealCoFHHandler() {
        World world = mock(World.class);
        TestEnergyHandler receiver = new TestEnergyHandler(1000, 1000);
        assertTrue(receiver.canConnectEnergy(ForgeDirection.UNKNOWN));

        TileEntityTreadmill treadmill = treadmill(world);
        when(world.getTileEntity(1, 64, 0)).thenReturn(receiver);

        sendRfEnergyToNearbyDevices(treadmill);

        assertEquals(1, receiver.getEnergyStored(ForgeDirection.UNKNOWN));
        assertEquals(1, receiver.getEnergyStored(ForgeDirection.WEST));
    }

    @Test
    public void aFullRealCoFHHandlerAcceptsNoMoreRf() {
        World world = mock(World.class);
        TestEnergyHandler receiver = new TestEnergyHandler(5, 5);
        receiver.setStored(5);

        TileEntityTreadmill treadmill = treadmill(world);
        when(world.getTileEntity(1, 64, 0)).thenReturn(receiver);

        sendRfEnergyToNearbyDevices(treadmill);

        assertEquals(5, receiver.getEnergyStored(ForgeDirection.UNKNOWN));
    }

    private static void sendRfEnergyToNearbyDevices(TileEntityTreadmill treadmill) {
        try {
            Method method = TileEntityTreadmill.class.getDeclaredMethod("sendRFEnergyToNearbyDevices");
            method.setAccessible(true);
            method.invoke(treadmill);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to invoke sendRFEnergyToNearbyDevices", e);
        }
    }

    private static TileEntityTreadmill treadmill(World world) {
        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.setWorldObj(world);
        treadmill.xCoord = 0;
        treadmill.yCoord = 64;
        treadmill.zCoord = 0;
        treadmill.latchedEnt = mock(EntityPig.class);
        treadmill.timeRunning = 0;
        return treadmill;
    }
}
