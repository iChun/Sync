package com.mrfuzzihead.sync.client.core;

/**
 * Single-use, time-limited confirmation store for syncing into an unloaded destination chunk. When the server
 * rejects an unconfirmed request it sends a {@code PacketSyncConfirm}; the client arms a window keyed by the target
 * shell position and dimension. Repeating the same sync request inside the window sends it as confirmed so the
 * server proceeds with the chunk-unloaded warning path.
 */
public final class SyncConfirmation {

    /** How long a confirmation remains valid after the server prompt arrives. */
    public static final long CONFIRM_WINDOW_MS = 5000L;

    private static boolean pending;
    private static int targetX;
    private static int targetY;
    private static int targetZ;
    private static int targetDim;
    private static long expiresAtMs;

    private SyncConfirmation() {}

    /** Remembers a pending sync target until {@code nowMs + CONFIRM_WINDOW_MS}. */
    public static void expect(int x, int y, int z, int dim, long nowMs) {
        pending = true;
        targetX = x;
        targetY = y;
        targetZ = z;
        targetDim = dim;
        expiresAtMs = nowMs + CONFIRM_WINDOW_MS;
    }

    /**
     * Consumes the pending confirmation. Returns true only when the pending target matches the supplied target and
     * the window has not expired. The pending state is cleared either way (single-use).
     */
    public static boolean consume(int x, int y, int z, int dim, long nowMs) {
        boolean matches = pending && targetX == x
            && targetY == y
            && targetZ == z
            && targetDim == dim
            && nowMs <= expiresAtMs;
        clear();
        return matches;
    }

    /** Drops any pending confirmation. */
    public static void clear() {
        pending = false;
        targetX = 0;
        targetY = 0;
        targetZ = 0;
        targetDim = 0;
        expiresAtMs = 0L;
    }
}
