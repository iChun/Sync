package com.mrfuzzihead.sync.common.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.mrfuzzihead.sync.common.shell.ShellState;

/**
 * Unit tests for the client-side shell list upsert helper. The helper only compares coordinates, so no Minecraft
 * environment is required.
 */
public class PacketShellStateUpsertTest {

    @Test
    public void upsertAppendsANewShell() {
        List<ShellState> shells = new ArrayList<ShellState>();
        ShellState state = new ShellState(1, 2, 3, 0);

        assertFalse(PacketShellState.upsertShell(shells, state));
        assertEquals(1, shells.size());
        assertSame(state, shells.get(0));
    }

    @Test
    public void upsertReplacesAnExistingShellInPlace() {
        ShellState first = new ShellState(1, 2, 3, 0);
        ShellState second = new ShellState(4, 5, 6, 0);
        List<ShellState> shells = new ArrayList<ShellState>();
        shells.add(first);
        shells.add(second);

        ShellState replacement = new ShellState(4, 5, 6, 0);

        assertTrue(PacketShellState.upsertShell(shells, replacement));
        assertEquals(2, shells.size());
        assertSame("the earlier entry keeps its position", first, shells.get(0));
        assertSame("the updated entry is the new object", replacement, shells.get(1));
    }

    @Test
    public void upsertDoesNotDuplicateWhenTheSameShellArrivesRepeatedly() {
        List<ShellState> shells = new ArrayList<ShellState>();
        ShellState state = new ShellState(7, 8, 9, -1);

        for (int i = 0; i < 50; i++) {
            boolean replaced = PacketShellState.upsertShell(shells, state);
            assertEquals(i > 0, replaced);
        }

        assertEquals(1, shells.size());
    }
}
