package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.common.core.ServerTaskQueue;

/**
 * Exercises the tick-drained server task queue without any Minecraft classes: ordering, isolation of a throwing task,
 * clearing and the empty-queue case.
 */
public class ServerTaskQueueTest {

    @Before
    public void setUp() {
        ServerTaskQueue.clear();
    }

    @After
    public void tearDown() {
        ServerTaskQueue.clear();
    }

    @Test
    public void enqueueDoesNotRunInline() {
        AtomicBoolean ran = new AtomicBoolean(false);

        ServerTaskQueue.enqueue(() -> ran.set(true));

        assertFalse(ran.get());
        assertEquals(1, ServerTaskQueue.size());
    }

    @Test
    public void drainRunsTasksInSubmissionOrder() {
        List<Integer> order = new ArrayList<>();

        ServerTaskQueue.enqueue(() -> order.add(1));
        ServerTaskQueue.enqueue(() -> order.add(2));
        ServerTaskQueue.enqueue(() -> order.add(3));

        ServerTaskQueue.drain();

        assertEquals(Arrays.asList(1, 2, 3), order);
        assertEquals(0, ServerTaskQueue.size());
    }

    @Test
    public void aThrowingTaskDoesNotStopLaterTasks() {
        AtomicInteger firstRuns = new AtomicInteger(0);
        AtomicBoolean secondRan = new AtomicBoolean(false);

        ServerTaskQueue.enqueue(() -> {
            firstRuns.incrementAndGet();
            throw new IllegalStateException("boom");
        });
        ServerTaskQueue.enqueue(() -> secondRan.set(true));

        ServerTaskQueue.drain();

        assertEquals(1, firstRuns.get());
        assertTrue(secondRan.get());
        assertEquals(0, ServerTaskQueue.size());
    }

    @Test
    public void drainOnAnEmptyQueueIsANoOp() {
        assertEquals(0, ServerTaskQueue.size());

        ServerTaskQueue.drain();
        ServerTaskQueue.drain();

        assertEquals(0, ServerTaskQueue.size());
    }

    @Test
    public void clearDropsPendingTasks() {
        AtomicBoolean firstRan = new AtomicBoolean(false);
        AtomicBoolean secondRan = new AtomicBoolean(false);

        ServerTaskQueue.enqueue(() -> firstRan.set(true));
        ServerTaskQueue.enqueue(() -> secondRan.set(true));

        ServerTaskQueue.clear();
        assertEquals(0, ServerTaskQueue.size());

        ServerTaskQueue.drain();

        assertFalse(firstRan.get());
        assertFalse(secondRan.get());
        assertEquals(0, ServerTaskQueue.size());
    }
}
