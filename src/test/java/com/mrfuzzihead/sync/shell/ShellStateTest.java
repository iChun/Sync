package com.mrfuzzihead.sync.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.shell.ShellState;

import ichun.common.core.config.Config;

/**
 * Unit tests for the per-shell construction state, covering defaults, coordinate matching, construction
 * progress accumulation and the ordering rules used by the shell list UI.
 */
public class ShellStateTest {

    private static final String POWER_KEY = "shellConstructionPowerRequirement";

    private Config previousConfig;
    private Config config;

    @Before
    public void setUp() {
        previousConfig = Sync.config;
        config = mock(Config.class);
        Sync.config = config;
    }

    @After
    public void tearDown() {
        Sync.config = previousConfig;
    }

    @Test
    public void constructorStoresCoordinatesAndDefaults() {
        ShellState state = new ShellState(3, 64, -7, 0);

        assertEquals(3, state.xCoord);
        assertEquals(64, state.yCoord);
        assertEquals(-7, state.zCoord);
        assertEquals(0, state.dimension);
        assertEquals("", state.name);
        assertEquals("", state.dimName);
        assertEquals(0.0F, state.buildProgress, 0.0001F);
        assertEquals(0.0F, state.powerReceived, 0.0001F);
        assertFalse(state.isConstructor);
        assertFalse(state.isHome);
        assertNull(state.playerState);
    }

    @Test
    public void matchesAcceptsIdenticalCoordinates() {
        ShellState state = new ShellState(1, 2, 3, 4);

        assertTrue(state.matches(new ShellState(1, 2, 3, 4)));
    }

    @Test
    public void matchesRejectsEveryDifferingCoordinate() {
        ShellState state = new ShellState(1, 2, 3, 4);

        assertFalse(state.matches(new ShellState(9, 2, 3, 4)));
        assertFalse(state.matches(new ShellState(1, 9, 3, 4)));
        assertFalse(state.matches(new ShellState(1, 2, 9, 4)));
        assertFalse(state.matches(new ShellState(1, 2, 3, 9)));
    }

    @Test
    public void tickAccumulatesReceivedPower() {
        when(config.getSessionInt(POWER_KEY)).thenReturn(100);

        ShellState state = new ShellState(0, 0, 0, 0);
        state.powerReceived = 10.0F;

        state.tick();
        assertEquals(10.0F, state.buildProgress, 0.0001F);

        state.tick();
        assertEquals(20.0F, state.buildProgress, 0.0001F);

        state.powerReceived = 0.5F;
        state.tick();
        assertEquals(20.5F, state.buildProgress, 0.0001F);
    }

    @Test
    public void tickClampsProgressAtConfiguredRequirement() {
        when(config.getSessionInt(POWER_KEY)).thenReturn(100);

        ShellState state = new ShellState(0, 0, 0, 0);
        state.buildProgress = 95.0F;
        state.powerReceived = 12.0F;

        state.tick();

        assertEquals(100.0F, state.buildProgress, 0.0001F);
    }

    @Test
    public void tickIsNoOpOnceRequirementReached() {
        when(config.getSessionInt(POWER_KEY)).thenReturn(100);

        ShellState state = new ShellState(0, 0, 0, 0);
        state.buildProgress = 100.0F;
        state.powerReceived = 25.0F;

        state.tick();

        assertEquals(100.0F, state.buildProgress, 0.0001F);
    }

    @Test
    public void tickDoesNothingWhenZeroPowerIsReceived() {
        when(config.getSessionInt(POWER_KEY)).thenReturn(100);

        ShellState state = new ShellState(0, 0, 0, 0);

        state.tick();

        assertEquals(0.0F, state.buildProgress, 0.0001F);
    }

    @Test
    public void tickIsNoOpAtTheRequirementEvenWithNegativePower() {
        when(config.getSessionInt(POWER_KEY)).thenReturn(100);

        ShellState state = new ShellState(0, 0, 0, 0);
        state.buildProgress = 100.0F;
        state.powerReceived = -5.0F;

        state.tick();

        assertEquals(100.0F, state.buildProgress, 0.0001F);
    }

    @Test
    public void compareToOrdersByDimensionName() {
        ShellState alpha = new ShellState(0, 0, 0, 0);
        alpha.dimName = "Alpha";
        ShellState beta = new ShellState(0, 0, 0, 0);
        beta.dimName = "Beta";

        assertTrue(alpha.compareTo(beta) < 0);
        assertTrue(beta.compareTo(alpha) > 0);
        assertEquals(0, alpha.compareTo(alpha));
    }

    @Test
    public void compareToPrefersConstructorOnEqualDimensionName() {
        ShellState constructor = new ShellState(0, 0, 0, 0);
        constructor.dimName = "Overworld";
        constructor.isConstructor = true;
        ShellState plain = new ShellState(0, 0, 0, 0);
        plain.dimName = "Overworld";

        assertEquals(-1, constructor.compareTo(plain));
        assertEquals(0, plain.compareTo(constructor));
    }

    @Test
    public void compareToDoesNotPreferNonConstructor() {
        ShellState first = new ShellState(0, 0, 0, 0);
        first.dimName = "Overworld";
        ShellState second = new ShellState(0, 0, 0, 0);
        second.dimName = "Overworld";

        assertEquals(0, first.compareTo(second));
    }

    @Test
    public void compareToReturnsDimensionOrderWhenBothAreConstructors() {
        ShellState first = new ShellState(0, 0, 0, 0);
        first.dimName = "Overworld";
        first.isConstructor = true;
        ShellState second = new ShellState(0, 0, 0, 0);
        second.dimName = "Overworld";
        second.isConstructor = true;

        assertEquals(0, first.compareTo(second));
    }

    @Test
    public void compareToIgnoresConstructorFlagWhenDimensionNamesDiffer() {
        ShellState constructor = new ShellState(0, 0, 0, 0);
        constructor.dimName = "Alpha";
        constructor.isConstructor = true;
        ShellState plain = new ShellState(0, 0, 0, 0);
        plain.dimName = "Beta";

        assertTrue(constructor.compareTo(plain) < 0);
    }

    @Test
    public void statesWithDifferentDimensionsAreNotEqualByContract() {
        ShellState overworld = new ShellState(0, 0, 0, 0);
        ShellState nether = new ShellState(0, 0, 0, -1);

        assertNotEquals(overworld.dimension, nether.dimension);
        assertFalse(overworld.matches(nether));
    }
}
