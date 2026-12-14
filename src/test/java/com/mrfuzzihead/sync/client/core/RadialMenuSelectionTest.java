package com.mrfuzzihead.sync.client.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.junit.Test;

import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

/**
 * Exercises the headless radial menu helper: which shells survive the dimension policy, the angle math, and the
 * cursor selection. The double removal that dropped an unrelated shell (or threw when the origin was last) is covered
 * by the first two tests.
 */
public class RadialMenuSelectionTest {

    // ------------------------------------------------------------------ visibleShells

    @Test
    public void visibleShellsRemovesTheOriginExactlyOnce() {
        List<ShellState> shells = sortedShells(visible(0, 64, 0, 0), visible(1, 64, 1, 0), visible(2, 64, 2, 0));
        TileEntityShellStorage origin = storage(mockWorld(0), 1, 64, 1);

        List<ShellState> visibleShells = RadialMenuSelection.visibleShells(shells, origin, 0, 0);

        assertEquals(2, visibleShells.size());
        assertSame(shells.get(0), visibleShells.get(0));
        assertSame(shells.get(2), visibleShells.get(1));
    }

    @Test
    public void visibleShellsDoesNotThrowWhenTheOriginIsTheLastEntry() {
        List<ShellState> shells = sortedShells(visible(0, 64, 0, 0), visible(1, 64, 1, 0), visible(2, 64, 2, 0));
        TileEntityShellStorage origin = storage(mockWorld(0), 2, 64, 2);

        List<ShellState> visibleShells = RadialMenuSelection.visibleShells(shells, origin, 0, 0);

        assertEquals(2, visibleShells.size());
        assertSame(shells.get(0), visibleShells.get(0));
        assertSame(shells.get(1), visibleShells.get(1));
    }

    @Test
    public void visibleShellsRemovesShellsWithNoPlayerPreview() {
        ShellState previewed = visible(0, 64, 0, 0);
        ShellState withoutPreview = new ShellState(1, 64, 1, 0);
        withoutPreview.playerState = null;

        List<ShellState> visibleShells = RadialMenuSelection
            .visibleShells(sortedShells(previewed, withoutPreview), null, 0, 0);

        assertEquals(1, visibleShells.size());
        assertSame(previewed, visibleShells.get(0));
    }

    @Test
    public void visibleShellsAppliesCrossDimensionPolicy() {
        ShellState overworld = visible(0, 64, 0, 0);
        ShellState nether = visible(1, 64, 1, -1);
        ShellState anotherNether = visible(2, 64, 2, -1);
        ShellState end = visible(3, 64, 3, 1);
        List<ShellState> shells = sortedShells(overworld, nether, anotherNether, end);

        List<ShellState> allowNone = RadialMenuSelection.visibleShells(shells, null, 0, 0);
        assertEquals(1, allowNone.size());
        assertSame(overworld, allowNone.get(0));

        List<ShellState> allowOneInOverworld = RadialMenuSelection.visibleShells(shells, null, 1, 0);
        assertEquals(3, allowOneInOverworld.size());
        assertTrue(allowOneInOverworld.contains(nether));
        assertTrue(allowOneInOverworld.contains(anotherNether));
        assertFalse(allowOneInOverworld.contains(end));

        List<ShellState> allowOneInEnd = RadialMenuSelection.visibleShells(shells, null, 1, 1);
        assertEquals(1, allowOneInEnd.size());
        assertSame(end, allowOneInEnd.get(0));

        List<ShellState> allowOneInNether = RadialMenuSelection.visibleShells(shells, null, 1, -1);
        assertEquals(3, allowOneInNether.size());
        assertFalse(allowOneInNether.contains(end));

        List<ShellState> allowAll = RadialMenuSelection.visibleShells(shells, null, 2, 0);
        assertEquals(4, allowAll.size());
    }

    @Test
    public void visibleShellsReturnsEmptyForANullList() {
        assertTrue(
            RadialMenuSelection.visibleShells(null, null, 2, 0)
                .isEmpty());
    }

    @Test
    public void visibleShellsSkipsNullEntries() {
        ShellState shell = visible(0, 64, 0, 0);
        List<ShellState> shells = new ArrayList<ShellState>();
        shells.add(null);
        shells.add(shell);

        List<ShellState> visibleShells = RadialMenuSelection.visibleShells(shells, null, 2, 0);

        assertEquals(1, visibleShells.size());
        assertSame(shell, visibleShells.get(0));
    }

    @Test
    public void visibleShellsCoversEachOriginCoordinateAndDimensionMismatch() {
        ShellState shell = visible(0, 64, 0, 0);

        assertTrue(
            "x mismatch should stay visible",
            RadialMenuSelection.visibleShells(sortedShells(shell), storage(mockWorld(0), 1, 64, 0), 2, 0)
                .contains(shell));
        assertTrue(
            "y mismatch should stay visible",
            RadialMenuSelection.visibleShells(sortedShells(shell), storage(mockWorld(0), 0, 65, 0), 2, 0)
                .contains(shell));
        assertTrue(
            "z mismatch should stay visible",
            RadialMenuSelection.visibleShells(sortedShells(shell), storage(mockWorld(0), 0, 64, 1), 2, 0)
                .contains(shell));
        assertTrue(
            "dimension mismatch should stay visible",
            RadialMenuSelection.visibleShells(sortedShells(shell), storage(mockWorld(-1), 0, 64, 0), 2, 0)
                .contains(shell));

        assertTrue(
            "exact coordinate and dimension match is the origin",
            RadialMenuSelection.visibleShells(sortedShells(shell), storage(mockWorld(0), 0, 64, 0), 2, 0)
                .isEmpty());
    }

    @Test
    public void visibleShellsCoversAllCrossDimensionPolicyCombinations() {
        int[] dimensions = { 0, -1, 1, 2 };

        for (int current : dimensions) {
            for (int other : dimensions) {
                ShellState shell = visible(0, 64, 0, other);
                List<ShellState> shells = sortedShells(shell);

                assertEquals(
                    "allow 0 hides other dimensions",
                    other == current,
                    RadialMenuSelection.visibleShells(shells, null, 0, current)
                        .contains(shell));

                boolean allowOneExpected = current == 1 ? other == 1 : other != 1;
                assertEquals(
                    "allow 1 pairs the End only with the End",
                    allowOneExpected,
                    RadialMenuSelection.visibleShells(shells, null, 1, current)
                        .contains(shell));

                assertTrue(
                    "allow 2 shows every dimension",
                    RadialMenuSelection.visibleShells(shells, null, 2, current)
                        .contains(shell));
            }
        }
    }

    @Test
    public void visibleShellsToleratesANullOriginWorld() {
        ShellState shell = visible(0, 64, 0, 0);
        TileEntityShellStorage origin = storage(null, 0, 64, 0);

        List<ShellState> visibleShells = RadialMenuSelection.visibleShells(sortedShells(shell), origin, 0, 0);

        assertEquals(1, visibleShells.size());
        assertSame(shell, visibleShells.get(0));
    }

    // ------------------------------------------------------------------ displayName

    @Test
    public void displayNameReturnsPlainNameForNonHomeShell() {
        ShellState state = visible(3, 64, -2, 0);
        state.name = "Base";

        assertEquals("Base", RadialMenuSelection.displayName(state));
    }

    @Test
    public void displayNameMarksHomeShells() {
        ShellState state = visible(3, 64, -2, 0);
        state.name = "Base";
        state.isHome = true;

        assertEquals(RadialMenuSelection.HOME_PREFIX + "Base", RadialMenuSelection.displayName(state));
        assertTrue(
            RadialMenuSelection.displayName(state)
                .startsWith("[Home]"));
    }

    @Test
    public void displayNameFallsBackToCoordinatesForBlankNames() {
        ShellState state = visible(3, 64, -2, 0);
        state.name = "   ";

        assertEquals("3, 64, -2", RadialMenuSelection.displayName(state));

        state.isHome = true;
        assertEquals(RadialMenuSelection.HOME_PREFIX + "3, 64, -2", RadialMenuSelection.displayName(state));
    }

    @Test
    public void displayNamePreservesColoredNames() {
        ShellState state = visible(3, 64, -2, 0);
        state.name = "\u00a7cRed Base";

        assertEquals("\u00a7cRed Base", RadialMenuSelection.displayName(state));

        state.isHome = true;
        assertEquals(RadialMenuSelection.HOME_PREFIX + "\u00a7cRed Base", RadialMenuSelection.displayName(state));
    }

    @Test
    public void displayNameIsSafeForNullStatesAndNames() {
        assertEquals("", RadialMenuSelection.displayName(null));

        ShellState state = visible(3, 64, -2, 0);
        state.name = null;
        assertEquals("3, 64, -2", RadialMenuSelection.displayName(state));
    }

    // ------------------------------------------------------------------ geometry

    @Test
    public void radialAngleMapsTheFourQuadrants() {
        assertEquals(0.0, RadialMenuSelection.radialAngle(0.0, 1.0), 1.0e-6);
        assertEquals(90.0, RadialMenuSelection.radialAngle(1.0, 0.0), 1.0e-6);
        assertEquals(180.0, RadialMenuSelection.radialAngle(0.0, -1.0), 1.0e-6);
        assertEquals(270.0, RadialMenuSelection.radialAngle(-1.0, 0.0), 1.0e-6);
    }

    @Test
    public void radialAngleIsTheDeadZoneSentinelInsideTheAcceptanceRadius() {
        assertEquals(-720.0, RadialMenuSelection.radialAngle(0.0, 0.0), 1.0e-6);
        assertEquals(-720.0, RadialMenuSelection.radialAngle(0.5, 0.5), 1.0e-6);
    }

    @Test
    public void radialAngleCoversTheRemainingQuadrantArms() {
        assertEquals(90.0, RadialMenuSelection.radialAngle(1.0, -1.0), 1.0e-6);
        assertEquals(270.0, RadialMenuSelection.radialAngle(-1.0, -1.0), 1.0e-6);
        assertEquals(270.0, RadialMenuSelection.radialAngle(-1.0, 0.0), 1.0e-6);
    }

    @Test
    public void placementAnglePlacesTheFirstEntryAtTheTop() {
        assertEquals(-Math.PI / 2.0, RadialMenuSelection.placementAngle(0, 4), 1.0e-9);
        assertEquals(0.0, RadialMenuSelection.placementAngle(1, 4), 1.0e-9);
        assertEquals(Math.PI / 2.0, RadialMenuSelection.placementAngle(2, 4), 1.0e-9);
    }

    @Test
    public void isHighlightedRejectsNonPositiveSizeAndSmallMagnitude() {
        assertFalse(RadialMenuSelection.isHighlighted(0, 0, 0.0, 1.0));
        assertFalse(RadialMenuSelection.isHighlighted(0, -1, 0.0, 1.0));
        assertFalse(RadialMenuSelection.isHighlighted(0, 4, 0.0, 0.6));
        assertTrue(RadialMenuSelection.isHighlighted(0, 4, 0.0, 0.7));
    }

    @Test
    public void isHighlightedWrapsTheTopSectorAcrossZero() {
        assertTrue(RadialMenuSelection.isHighlighted(0, 4, 0.0, 1.0));
        assertTrue(RadialMenuSelection.isHighlighted(0, 4, 44.0, 1.0));
        assertTrue(RadialMenuSelection.isHighlighted(0, 4, 359.0, 1.0));
        assertFalse(RadialMenuSelection.isHighlighted(0, 4, 200.0, 1.0));
        assertFalse(RadialMenuSelection.isHighlighted(0, 4, -10.0, 1.0));
    }

    @Test
    public void isHighlightedRejectsAnglesOutsideANonTopSector() {
        assertTrue(RadialMenuSelection.isHighlighted(1, 4, 90.0, 1.0));
        assertFalse(RadialMenuSelection.isHighlighted(1, 4, 44.0, 1.0));
        assertFalse(RadialMenuSelection.isHighlighted(1, 4, 136.0, 1.0));
    }

    @Test
    public void isHighlightedSelectsExactlyOneEntryPerSector() {
        int size = 4;
        double leeway = 360.0 / size;

        for (int index = 0; index < size; index++) {
            double angle = leeway * index;
            assertTrue(
                "entry " + index + " must be highlighted at " + angle,
                RadialMenuSelection.isHighlighted(index, size, angle, 1.0));

            int highlighted = 0;
            for (int other = 0; other < size; other++) {
                if (RadialMenuSelection.isHighlighted(other, size, angle, 1.0)) {
                    highlighted++;
                }
            }

            assertEquals(1, highlighted);
        }
    }

    // ------------------------------------------------------------------ select

    @Test
    public void selectReturnsNullForAnEmptyList() {
        assertNull(RadialMenuSelection.select(new ArrayList<ShellState>(), null, 0, 0, 1.0, 1.0));
    }

    @Test
    public void selectReturnsTheShellUnderTheCursor() {
        List<ShellState> shells = sortedShells(
            visible(0, 64, 0, 0),
            visible(1, 64, 1, 0),
            visible(2, 64, 2, 0),
            visible(3, 64, 3, 0));

        ShellState selected = RadialMenuSelection.select(shells, null, 0, 0, 0.0, -1.0);

        assertSame(shells.get(2), selected);
    }

    @Test
    public void selectIgnoresStickInputInsideTheDeadZone() {
        List<ShellState> shells = sortedShells(visible(0, 64, 0, 0), visible(1, 64, 1, 0));

        assertNull(RadialMenuSelection.select(shells, null, 0, 0, 0.1, 0.1));
    }

    // ------------------------------------------------------------------ helpers

    private static ShellState visible(int x, int y, int z, int dimension) {
        ShellState state = new ShellState(x, y, z, dimension);
        state.playerState = mock(EntityPlayer.class);
        return state;
    }

    private static List<ShellState> sortedShells(ShellState... shells) {
        List<ShellState> ordered = new ArrayList<>();
        Collections.addAll(ordered, shells);
        Collections.sort(ordered);
        return ordered;
    }

    /** Origin storage mock; a null world models a disconnected client. */
    private static TileEntityShellStorage storage(World world, int x, int y, int z) {
        TileEntityShellStorage storage = mock(TileEntityShellStorage.class);
        storage.xCoord = x;
        storage.yCoord = y;
        storage.zCoord = z;
        when(storage.getWorldObj()).thenReturn(world);
        return storage;
    }

    private static World mockWorld(int dimensionId) {
        World world = mock(World.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        try {
            Field field = World.class.getDeclaredField("provider");
            field.setAccessible(true);
            field.set(world, provider);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to install the world provider", e);
        }
        return world;
    }
}
