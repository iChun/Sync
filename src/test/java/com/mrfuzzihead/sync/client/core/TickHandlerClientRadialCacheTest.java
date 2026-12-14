package com.mrfuzzihead.sync.client.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import org.junit.Test;

import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.packet.PacketTestSupport;

/**
 * Verifies the radial menu shell cache on {@link TickHandlerClient}: sorting and filtering still match the pure
 * helper, unchanged reads reuse the cached list without rebuilding, and list replacements, field mutations, filter
 * changes and origin changes all invalidate the cache.
 */
public class TickHandlerClientRadialCacheTest extends PacketTestSupport {

    @Test
    public void getRadialShellsSortsAndFiltersAndReusesTheCachedList() {
        ShellState beta = shell(2, 64, 0, 0, "Beta");
        ShellState alpha = shell(1, 64, 0, 0, "Alpha");
        ShellState nether = shell(3, 64, 0, -1, "Nether");
        tickHandlerClient.shells.add(beta);
        tickHandlerClient.shells.add(nether);
        tickHandlerClient.shells.add(alpha);
        tickHandlerClient.lockedStorage = storage(mockWorld(0, "Overworld"), 99, 64, 0);

        List<ShellState> first = tickHandlerClient.getRadialShells(0, 0);
        List<ShellState> second = tickHandlerClient.getRadialShells(0, 0);

        assertEquals(2, first.size());
        assertSame(alpha, first.get(0));
        assertSame(beta, first.get(1));
        assertSame(first, second);
        assertEquals(1, tickHandlerClient.radialShellsRebuildCount);
    }

    @Test
    public void addingReplacingAndClearingShellsInvalidatesTheCache() {
        ShellState alpha = shell(1, 64, 0, 0, "Alpha");
        ShellState beta = shell(2, 64, 0, 0, "Beta");
        tickHandlerClient.shells.add(alpha);
        tickHandlerClient.shells.add(beta);

        List<ShellState> initial = tickHandlerClient.getRadialShells(0, 0);
        assertEquals(2, initial.size());
        assertEquals(1, tickHandlerClient.radialShellsRebuildCount);

        ShellState gamma = shell(3, 64, 0, 0, "Gamma");
        tickHandlerClient.shells.add(gamma);
        List<ShellState> afterAdd = tickHandlerClient.getRadialShells(0, 0);
        assertEquals(3, afterAdd.size());
        assertSame(gamma, afterAdd.get(2));
        assertNotSame(initial, afterAdd);
        assertEquals(2, tickHandlerClient.radialShellsRebuildCount);

        // Same list size, same coordinates and dimension, but a different element identity and sort name.
        ShellState replacement = shell(1, 64, 0, 0, "Zeta");
        tickHandlerClient.shells.set(0, replacement);
        List<ShellState> afterReplace = tickHandlerClient.getRadialShells(0, 0);
        assertEquals(3, afterReplace.size());
        assertFalse(afterReplace.contains(alpha));
        assertSame(replacement, afterReplace.get(2));
        assertEquals(3, tickHandlerClient.radialShellsRebuildCount);

        tickHandlerClient.shells.clear();
        List<ShellState> afterClear = tickHandlerClient.getRadialShells(0, 0);
        assertTrue(afterClear.isEmpty());
        assertEquals(4, tickHandlerClient.radialShellsRebuildCount);
    }

    @Test
    public void fieldMutationsOnTheSameShellInvalidateTheCache() {
        ShellState alpha = shell(1, 64, 0, 0, "Alpha");
        ShellState beta = shell(2, 64, 0, 0, "Beta");
        tickHandlerClient.shells.add(alpha);
        tickHandlerClient.shells.add(beta);

        List<ShellState> initial = tickHandlerClient.getRadialShells(0, 0);
        assertSame(alpha, initial.get(0));
        assertSame(beta, initial.get(1));

        beta.dimName = "0";
        List<ShellState> afterRename = tickHandlerClient.getRadialShells(0, 0);
        assertSame(beta, afterRename.get(0));
        assertSame(alpha, afterRename.get(1));
        assertEquals(2, tickHandlerClient.radialShellsRebuildCount);

        alpha.playerState = null;
        List<ShellState> afterHide = tickHandlerClient.getRadialShells(0, 0);
        assertEquals(1, afterHide.size());
        assertSame(beta, afterHide.get(0));
        assertEquals(3, tickHandlerClient.radialShellsRebuildCount);

        alpha.playerState = mock(EntityPlayer.class);
        alpha.isConstructor = true;
        beta.dimName = "Alpha";
        List<ShellState> afterConstructorChange = tickHandlerClient.getRadialShells(0, 0);
        assertEquals(2, afterConstructorChange.size());
        assertSame(alpha, afterConstructorChange.get(0));
        assertEquals(4, tickHandlerClient.radialShellsRebuildCount);
    }

    @Test
    public void filterInputsAndOriginChangesInvalidateTheCache() {
        ShellState overworld = shell(1, 64, 0, 0, "Alpha");
        ShellState nether = shell(2, 64, 0, -1, "Nether");
        ShellState end = shell(3, 64, 0, 1, "End");
        tickHandlerClient.shells.add(overworld);
        tickHandlerClient.shells.add(nether);
        tickHandlerClient.shells.add(end);

        assertEquals(
            1,
            tickHandlerClient.getRadialShells(0, 0)
                .size());
        assertEquals(1, tickHandlerClient.radialShellsRebuildCount);

        assertEquals(
            3,
            tickHandlerClient.getRadialShells(0, 2)
                .size());
        assertEquals(2, tickHandlerClient.radialShellsRebuildCount);

        List<ShellState> inEnd = tickHandlerClient.getRadialShells(1, 1);
        assertEquals(1, inEnd.size());
        assertSame(end, inEnd.get(0));
        assertEquals(3, tickHandlerClient.radialShellsRebuildCount);

        TileEntityShellStorage origin = storage(mockWorld(1, "The End"), end.xCoord, 64, 0);
        tickHandlerClient.lockedStorage = origin;
        List<ShellState> withOrigin = tickHandlerClient.getRadialShells(1, 1);
        assertTrue(withOrigin.isEmpty());
        assertEquals(4, tickHandlerClient.radialShellsRebuildCount);

        origin.xCoord = 50;
        List<ShellState> movedOrigin = tickHandlerClient.getRadialShells(1, 1);
        assertEquals(1, movedOrigin.size());
        assertSame(end, movedOrigin.get(0));
        assertEquals(5, tickHandlerClient.radialShellsRebuildCount);
    }

    @Test
    public void markShellsDirtyForcesARebuild() {
        tickHandlerClient.shells.add(shell(1, 64, 0, 0, "Alpha"));
        List<ShellState> first = tickHandlerClient.getRadialShells(0, 0);
        assertEquals(1, tickHandlerClient.radialShellsRebuildCount);

        tickHandlerClient.markShellsDirty();
        List<ShellState> second = tickHandlerClient.getRadialShells(0, 0);
        assertEquals(2, tickHandlerClient.radialShellsRebuildCount);
        assertEquals(1, second.size());
        assertNotSame(first, second);
    }

    private static ShellState shell(int x, int y, int z, int dimension, String dimName) {
        ShellState state = new ShellState(x, y, z, dimension);
        state.dimName = dimName;
        state.playerState = mock(EntityPlayer.class);
        return state;
    }

    private static TileEntityShellStorage storage(World world, int x, int y, int z) {
        TileEntityShellStorage storage = mock(TileEntityShellStorage.class);
        storage.xCoord = x;
        storage.yCoord = y;
        storage.zCoord = z;
        when(storage.getWorldObj()).thenReturn(world);
        return storage;
    }
}
