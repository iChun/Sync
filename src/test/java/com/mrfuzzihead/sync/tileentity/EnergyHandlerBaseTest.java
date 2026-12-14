package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;

import net.minecraftforge.common.util.ForgeDirection;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.tileentity.EnergyHandlerBase;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.Optional;
import ichun.common.core.config.Config;

/**
 * Shared contract tests for {@link EnergyHandlerBase}: the inherited read-only energy handler methods, the per-class
 * connection block rule and the no-CoFH loading invariant.
 */
public class EnergyHandlerBaseTest {

    private static final String ENERGY_HANDLER = "cofh.api.energy.IEnergyHandler";

    private Config previousConfig;

    private Config config;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.config = mock(Config.class);
        when(this.config.getSessionInt("ratioRF")).thenReturn(2);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);
        when(this.config.getSessionInt("shellStoragePowerRequirement")).thenReturn(1000);
        Sync.config = this.config;
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
    }

    @Test
    public void energyReadsReturnZeroForEveryDirection() {
        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        TileEntityShellStorage storage = new TileEntityShellStorage();
        TileEntityTreadmill treadmill = new TileEntityTreadmill();

        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            assertEquals("constructor extractEnergy", 0, constructor.extractEnergy(dir, 1000, false));
            assertEquals("storage extractEnergy", 0, storage.extractEnergy(dir, 1000, false));
            assertEquals("treadmill extractEnergy", 0, treadmill.extractEnergy(dir, 1000, false));

            assertEquals("constructor getEnergyStored", 0, constructor.getEnergyStored(dir));
            assertEquals("storage getEnergyStored", 0, storage.getEnergyStored(dir));
            assertEquals("treadmill getEnergyStored", 0, treadmill.getEnergyStored(dir));

            assertEquals("constructor getMaxEnergyStored", 0, constructor.getMaxEnergyStored(dir));
            assertEquals("storage getMaxEnergyStored", 0, storage.getMaxEnergyStored(dir));
            assertEquals("treadmill getMaxEnergyStored", 0, treadmill.getMaxEnergyStored(dir));
        }
    }

    @Test
    public void constructorAndStorageBlockOnlyTheTopHalf() {
        TileEntityShellConstructor constructorBottom = new TileEntityShellConstructor();
        TileEntityShellConstructor constructorTop = new TileEntityShellConstructor();
        constructorTop.top = true;
        TileEntityShellStorage storageBottom = new TileEntityShellStorage();
        TileEntityShellStorage storageTop = new TileEntityShellStorage();
        storageTop.top = true;

        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            assertTrue(constructorBottom.canConnectEnergy(dir));
            assertFalse(constructorTop.canConnectEnergy(dir));
            assertTrue(storageBottom.canConnectEnergy(dir));
            assertFalse(storageTop.canConnectEnergy(dir));
        }
    }

    @Test
    public void treadmillBlocksOnlyTheBackHalf() {
        TileEntityTreadmill front = new TileEntityTreadmill();
        front.back = false;
        TileEntityTreadmill back = new TileEntityTreadmill();
        back.back = true;

        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            assertTrue(front.canConnectEnergy(dir));
            assertFalse(back.canConnectEnergy(dir));
        }
    }

    @Test
    public void receiveEnergyStillVariesPerClass() {
        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setPlayerName("Alice");
        assertEquals("constructor caps intake at 24", 24, constructor.receiveEnergy(ForgeDirection.UP, 500, false));

        TileEntityShellStorage storage = new TileEntityShellStorage();
        assertEquals(
            "storage caps intake at its configured requirement",
            1000,
            storage.receiveEnergy(ForgeDirection.UP, 5000, false));

        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        assertEquals("treadmill never accepts energy", 0, treadmill.receiveEnergy(ForgeDirection.UP, 500, false));
    }

    @Test
    public void baseDoesNotImplementEnergyHandlerDirectly() {
        for (Class<?> iface : EnergyHandlerBase.class.getInterfaces()) {
            assertFalse("base must load without CoFH", ENERGY_HANDLER.equals(iface.getName()));
        }
        assertFalse(
            ENERGY_HANDLER.equals(
                EnergyHandlerBase.class.getSuperclass()
                    .getName()));
    }

    @Test
    public void concreteClassesDeclareTheOptionalEnergyHandlerInterface() throws Exception {
        assertDeclaresOptionalEnergyHandler(TileEntityDualVertical.class);
        assertDeclaresOptionalEnergyHandler(TileEntityShellConstructor.class);
        assertDeclaresOptionalEnergyHandler(TileEntityShellStorage.class);
        assertDeclaresOptionalEnergyHandler(TileEntityTreadmill.class);
    }

    @Test
    public void baseMethodsCarryTheOptionalMethodAnnotation() throws Exception {
        for (String name : new String[] { "extractEnergy", "getEnergyStored", "getMaxEnergyStored",
            "canConnectEnergy" }) {
            boolean annotated = false;
            for (Method method : EnergyHandlerBase.class.getDeclaredMethods()) {
                if (method.getName()
                    .equals(name) && method.isAnnotationPresent(Optional.Method.class)) {
                    annotated = true;
                    assertEquals(
                        "CoFHCore",
                        method.getAnnotation(Optional.Method.class)
                            .modid());
                }
            }
            assertTrue("missing @Optional.Method on " + name, annotated);
        }
    }

    /**
     * Walks the class hierarchy because the constructor and storage inherit the annotation from
     * {@link TileEntityDualVertical}.
     */
    private static void assertDeclaresOptionalEnergyHandler(Class<?> type) {
        boolean found = false;
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Annotation annotation : current.getDeclaredAnnotations()) {
                if (annotation instanceof Optional.Interface) {
                    Optional.Interface optionalInterface = (Optional.Interface) annotation;
                    if (ENERGY_HANDLER.equals(optionalInterface.iface())) {
                        found = true;
                        assertEquals("CoFHCore", optionalInterface.modid());
                    }
                }
            }
        }
        assertTrue(type.getSimpleName() + " must declare @Optional.Interface for " + ENERGY_HANDLER, found);
    }
}
