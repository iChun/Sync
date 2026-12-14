package com.mrfuzzihead.sync.client.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class SyncConfirmationTest {

    @Before
    public void reset() {
        SyncConfirmation.clear();
    }

    @Test
    public void matchingTargetInsideTheWindowIsConsumed() {
        SyncConfirmation.expect(4, 5, 6, 1, 1000L);

        assertTrue(SyncConfirmation.consume(4, 5, 6, 1, 1000L));
    }

    @Test
    public void targetIsValidUntilTheWindowExpires() {
        SyncConfirmation.expect(4, 5, 6, 1, 1000L);

        assertTrue(SyncConfirmation.consume(4, 5, 6, 1, 1000L + SyncConfirmation.CONFIRM_WINDOW_MS));
    }

    @Test
    public void mismatchCoordinatesReturnsFalseAndClears() {
        SyncConfirmation.expect(4, 5, 6, 1, 1000L);

        assertFalse(SyncConfirmation.consume(4, 5, 7, 1, 1100L));
        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, 1100L));
    }

    @Test
    public void mismatchDimensionReturnsFalseAndClears() {
        SyncConfirmation.expect(4, 5, 6, 1, 1000L);

        assertFalse(SyncConfirmation.consume(4, 5, 6, 0, 1100L));
        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, 1100L));
    }

    @Test
    public void expiredExpectationReturnsFalseAndClears() {
        SyncConfirmation.expect(4, 5, 6, 1, 1000L);

        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, 1000L + SyncConfirmation.CONFIRM_WINDOW_MS + 1L));
        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, 1000L + 1L));
    }

    @Test
    public void consumeIsSingleUse() {
        SyncConfirmation.expect(4, 5, 6, 1, 1000L);

        assertTrue(SyncConfirmation.consume(4, 5, 6, 1, 1100L));
        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, 1200L));
    }

    @Test
    public void consumeWithoutExpectationReturnsFalse() {
        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, 1000L));
    }

    @Test
    public void clearDropsThePendingExpectation() {
        SyncConfirmation.expect(4, 5, 6, 1, 1000L);

        SyncConfirmation.clear();

        assertFalse(SyncConfirmation.consume(4, 5, 6, 1, 1100L));
    }
}
