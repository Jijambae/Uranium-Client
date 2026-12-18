package com.example.client.api;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Callable;

/** Thread-safe ingress queue. Tasks execute only when drained on the Minecraft client thread. */
public final class ClientTaskQueue {
    private static final int DEFAULT_BATCH_LIMIT = 128;
    private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();

    public void execute(Runnable task) { tasks.add(Objects.requireNonNull(task, "task")); }

    public <T> CompletableFuture<T> submit(Callable<T> task) {
        Objects.requireNonNull(task, "task");
        CompletableFuture<T> result = new CompletableFuture<>();
        execute(() -> {
            try { result.complete(task.call()); }
            catch (Throwable error) { result.completeExceptionally(error); }
        });
        return result;
    }

    /** Runs at most 128 queued tasks to prevent a burst from monopolizing one client tick. */
    public int drain() {
        int processed = 0;
        while (processed < DEFAULT_BATCH_LIMIT) {
            Runnable task = tasks.poll();
            if (task == null) break;
            try { task.run(); } catch (Throwable error) {
                // A failed task must not prevent later tasks from being processed.
                com.example.TemplateMod.LOGGER.error("Queued client task failed", error);
            }
            processed++;
        }
        return processed;
    }

    public int pendingCount() { return tasks.size(); }
    public void clear() {
        Runnable task;
        while ((task = tasks.poll()) != null) { /* discard pending work during shutdown */ }
    }
}
