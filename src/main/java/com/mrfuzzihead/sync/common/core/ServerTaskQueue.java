package com.mrfuzzihead.sync.common.core;

import java.util.concurrent.ConcurrentLinkedQueue;

import org.apache.logging.log4j.Level;

import com.mrfuzzihead.sync.Sync;

/**
 * A tick-drained task queue that moves world mutations off the netty I/O thread and onto the server thread.
 * <p>
 * Minecraft 1.7.10 has no {@code MinecraftServer.addScheduledTask} (that API only exists in 1.8+), so the supported
 * pattern is a queue that the server tick drains. Tasks are always queued; {@link #enqueue(Runnable)} never runs
 * anything inline, which is what makes it safe to call from a packet handler.
 */
public final class ServerTaskQueue {

    private static final ConcurrentLinkedQueue<Runnable> PENDING = new ConcurrentLinkedQueue<>();

    private static boolean draining;

    private ServerTaskQueue() {}

    /**
     * Queues a task for the next server tick. A null task is ignored. The task is never executed on the calling
     * thread.
     */
    public static void enqueue(Runnable task) {
        if (task == null) {
            return;
        }

        PENDING.add(task);
    }

    /**
     * Runs every currently queued task, in submission order, on the calling thread. A task that throws is logged and
     * skipped so one bad packet cannot wedge the queue. Re-entry is prevented: a task that calls {@link #drain()}
     * again is a no-op.
     */
    public static void drain() {
        if (draining) {
            return;
        }

        draining = true;
        try {
            Runnable task;
            while ((task = PENDING.poll()) != null) {
                try {
                    task.run();
                } catch (Throwable t) {
                    Sync.logger.log(Level.ERROR, "Caught an exception running a queued server task: " + task, t);
                }
            }
        } finally {
            draining = false;
        }
    }

    /**
     * Drops every pending task without running it. Used on server stop and by test teardown.
     */
    public static void clear() {
        PENDING.clear();
    }

    /**
     * Number of tasks waiting to be drained. Intended for tests, which live outside this package.
     */
    public static int size() {
        return PENDING.size();
    }
}
