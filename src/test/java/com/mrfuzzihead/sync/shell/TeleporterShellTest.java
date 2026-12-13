package com.mrfuzzihead.sync.shell;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import net.minecraft.entity.Entity;
import net.minecraft.world.WorldServer;

import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.common.shell.TeleporterShell;

/**
 * Unit tests for the shell teleporter that relocates entities to a stored shell position.
 */
public class TeleporterShellTest {

    private static final int DIMENSION = -1;
    private static final int POS_X = 10;
    private static final int POS_Y = 64;
    private static final int POS_Z = -3;
    private static final float YAW = 90.0F;
    private static final float PITCH = 15.0F;

    private WorldServer world;

    @Before
    public void setUp() {
        world = mock(WorldServer.class);
    }

    @Test
    public void sevenArgumentConstructorCopiesAllFields() {
        TeleporterShell teleporter = new TeleporterShell(world, DIMENSION, POS_X, POS_Y, POS_Z, YAW, PITCH);

        assertEquals(DIMENSION, teleporter.dimension);
        assertEquals(POS_X, teleporter.xPos);
        assertEquals(POS_Y, teleporter.yPos);
        assertEquals(POS_Z, teleporter.zPos);
        assertEquals(YAW, teleporter.playerYaw, 0.0F);
        assertEquals(PITCH, teleporter.playerPitch, 0.0F);
    }

    @Test
    public void worldOnlyConstructorLeavesTargetUnset() {
        TeleporterShell teleporter = new TeleporterShell(world);

        assertEquals(0, teleporter.dimension);
        assertEquals(0, teleporter.xPos);
        assertEquals(0, teleporter.yPos);
        assertEquals(0, teleporter.zPos);
        assertEquals(0.0F, teleporter.playerYaw, 0.0F);
        assertEquals(0.0F, teleporter.playerPitch, 0.0F);
    }

    @Test
    public void placeInPortalCentersEntityOnBlockAndAppliesAngles() {
        TeleporterShell teleporter = new TeleporterShell(world, DIMENSION, POS_X, POS_Y, POS_Z, YAW, PITCH);
        Entity entity = mock(Entity.class);

        teleporter.placeInPortal(entity, 0.0D, 0.0D, 0.0D, 0.0F);

        verify(entity).setLocationAndAngles(POS_X + 0.5D, (double) POS_Y, POS_Z + 0.5D, YAW, PITCH);
    }

    @Test
    public void placeInPortalZeroesEntityMotion() {
        TeleporterShell teleporter = new TeleporterShell(world, DIMENSION, POS_X, POS_Y, POS_Z, YAW, PITCH);
        Entity entity = mock(Entity.class);
        entity.motionX = 1.5D;
        entity.motionY = -0.25D;
        entity.motionZ = 3.0D;

        teleporter.placeInPortal(entity, 1.0D, 2.0D, 3.0D, 45.0F);

        assertEquals(0.0D, entity.motionX, 0.0D);
        assertEquals(0.0D, entity.motionY, 0.0D);
        assertEquals(0.0D, entity.motionZ, 0.0D);
    }

    @Test
    public void removeStalePortalLocationsDoesNothing() {
        TeleporterShell teleporter = new TeleporterShell(world, DIMENSION, POS_X, POS_Y, POS_Z, YAW, PITCH);
        clearInvocations(world);

        teleporter.removeStalePortalLocations(1234L);

        verifyNoInteractions(world);
    }
}
