package com.mrfuzzihead.sync.client.core;

import java.util.ArrayList;
import java.util.List;

import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

/**
 * Pure radial menu geometry and visibility policy. Deliberately free of Minecraft client, OpenGL and configuration
 * access so the shell filtering and the cursor geometry can be unit tested headlessly. Callers own the sort order of
 * the shell list; the order of that list is the order the entries are drawn in.
 */
public final class RadialMenuSelection {

    /** Stick magnitude below which the radial menu treats the cursor as centered. */
    public static final double MAG_ACCEPTANCE = 0.8;

    /** Sentinel returned by {@link #radialAngle(double, double)} while the stick is inside the dead zone. */
    public static final double DEAD_ZONE_ANGLE = -720.0;

    /** Prefix drawn before the label of a home shell in the radial list. */
    public static final String HOME_PREFIX = "[Home] ";

    private RadialMenuSelection() {}

    /**
     * Returns the label drawn next to a radial entry. Home shells get a visible marker, blank names fall back to the
     * shell coordinates, and colored names are kept intact.
     */
    public static String displayName(ShellState state) {
        if (state == null) {
            return "";
        }

        String name = state.name == null ? "" : state.name;
        if (name.trim()
            .isEmpty()) {
            name = state.xCoord + ", " + state.yCoord + ", " + state.zCoord;
        }

        return state.isHome ? HOME_PREFIX + name : name;
    }

    /**
     * Returns a new list holding the shells the player may select from, applying the dimension policy and hiding the
     * origin shell. At most one entry is removed per shell, and every shell is examined exactly once.
     *
     * @param sortedShells          the caller's sorted shell list, read but never modified
     * @param lockedStorage         the origin storage the player is locked to, may be null
     * @param allowCrossDimensional the session setting: 0 hides other dimensions, 1 allows End only, 2 allows all
     * @param currentDimension      the dimension the player is currently in
     */
    public static List<ShellState> visibleShells(List<ShellState> sortedShells, TileEntityShellStorage lockedStorage,
        int allowCrossDimensional, int currentDimension) {
        List<ShellState> visible = new ArrayList<>();
        if (sortedShells == null) {
            return visible;
        }

        for (ShellState state : sortedShells) {
            if (state == null || isHiddenByPolicy(state, allowCrossDimensional, currentDimension)
                || isOriginShell(state, lockedStorage)) {
                continue;
            }

            visible.add(state);
        }

        return visible;
    }

    /**
     * Degrees on the menu for the supplied stick deltas, or {@link #DEAD_ZONE_ANGLE} when the stick is inside the dead
     * zone. The quadrant adjustments reproduce the original menu math.
     */
    public static double radialAngle(double deltaX, double deltaY) {
        if (Math.sqrt(deltaX * deltaX + deltaY * deltaY) <= MAG_ACCEPTANCE) {
            return DEAD_ZONE_ANGLE;
        }

        double aSin = Math.toDegrees(Math.asin(deltaX));
        if (deltaY >= 0.0 && deltaX >= 0.0) {
            return aSin;
        } else if (deltaY < 0.0 && deltaX >= 0.0) {
            return 90.0 + (90.0 - aSin);
        } else if (deltaY < 0.0 && deltaX < 0.0) {
            return 180.0 - aSin;
        } else {
            return 270.0 + (90.0 + aSin);
        }
    }

    /** Radial menu placement angle in radians for entry {@code index} of {@code size}. */
    public static double placementAngle(int index, int size) {
        return (Math.PI * 2) * index / size - Math.toRadians(90.0);
    }

    /**
     * True when entry {@code index} of {@code size} is under the cursor.
     *
     * @param magnitude the stick magnitude, optionally rounded by the caller
     */
    public static boolean isHighlighted(int index, int size, double radialAngle, double magnitude) {
        if (size <= 0 || magnitude <= MAG_ACCEPTANCE * 0.75) {
            return false;
        }

        double leeway = 360.0 / size;
        if (index == 0) {
            return radialAngle < leeway / 2 && radialAngle >= 0 || radialAngle > 360.0 - leeway / 2;
        }

        return radialAngle < leeway * index + leeway / 2 && radialAngle > leeway * index - leeway / 2;
    }

    /** The shell under the cursor, or null when nothing is selected. */
    public static ShellState select(List<ShellState> sortedShells, TileEntityShellStorage lockedStorage,
        int allowCrossDimensional, int currentDimension, double deltaX, double deltaY) {
        List<ShellState> visible = visibleShells(sortedShells, lockedStorage, allowCrossDimensional, currentDimension);
        if (visible.isEmpty()) {
            return null;
        }

        double mag = Math.sqrt(deltaX * deltaX + deltaY * deltaY);
        if (mag > 0.9999999) {
            mag = Math.round(mag);
        }

        double angle = radialAngle(deltaX, deltaY);
        for (int i = 0; i < visible.size(); i++) {
            if (isHighlighted(i, visible.size(), angle, mag)) {
                return visible.get(i);
            }
        }

        return null;
    }

    private static boolean isHiddenByPolicy(ShellState state, int allowCrossDimensional, int currentDimension) {
        if (state.playerState == null) {
            return true;
        }

        if (state.dimension == currentDimension) {
            return false;
        }

        if (allowCrossDimensional == 0) {
            return true;
        }

        if (allowCrossDimensional == 1) {
            return state.dimension == 1 && currentDimension != 1 || state.dimension != 1 && currentDimension == 1;
        }

        return false;
    }

    private static boolean isOriginShell(ShellState state, TileEntityShellStorage lockedStorage) {
        if (lockedStorage == null || lockedStorage.getWorldObj() == null) {
            return false;
        }

        return lockedStorage.xCoord == state.xCoord && lockedStorage.yCoord == state.yCoord
            && lockedStorage.zCoord == state.zCoord
            && lockedStorage.getWorldObj().provider.dimensionId == state.dimension;
    }
}
