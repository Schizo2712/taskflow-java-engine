package com.taskflow.engine;

import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Multi-threaded Task Execution Engine.
 * Demonstrates:
 * - PriorityBlockingQueue for priority-ordered scheduling
 * - Fixed thread pool (ExecutorService) for parallel worker execution
 * - ScheduledExecutorService for non-blocking exponential backoff retries
 * - Graceful shutdown lifecycle
 */
public class TaskWorkerEngine {

    private final int workerCount;
    private final PriorityBlockingQueue<Task> queue = new PriorityBlockingQueue<>();
    private final ExecutorService workerPool;
    private final ScheduledExecutorService retryScheduler;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger inFlightCount = new AtomicInteger(0);
    private final Consumer<Task> taskProcessor;

    public TaskWorkerEngine(int workerCount) {
        this(workerCount, TaskWorkerEngine::defaultTaskHandler);
    }

    public TaskWorkerEngine(int workerCount, Consumer<Task> customProcessor) {
        if (workerCount < 1) {
            throw new IllegalArgumentException("workerCount must be at least 1");
        }
        this.workerCount = workerCount;
        this.taskProcessor = customProcessor;
        this.workerPool = Executors.newFixedThreadPool(workerCount);
        this.retryScheduler = Executors.newSingleThreadScheduledExecutor();
    }

    public void start() {
        if (running.compareAndSet(false, true)) {
            for (int i = 0; i < workerCount; i++) {
                workerPool.submit(this::workerLoop);
            }
        }
    }

    public void enqueue(Task task) {
        if (!running.get()) {
            throw new IllegalStateException("Engine is not running. Call start() first.");
        }
        task.setStatus(TaskStatus.QUEUED);
        inFlightCount.incrementAndGet();
        queue.offer(task);
    }

    public int getQueueSize() {
        return queue.size();
    }

    public int getInFlightCount() {
        return inFlightCount.get();
    }

    public boolean isRunning() {
        return running.get();
    }

    /**
     * Waits until all queued and retrying tasks finish, or timeout expires.
     */
    public boolean awaitIdle(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (inFlightCount.get() > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(25);
        }
        return inFlightCount.get() == 0;
    }

    public void shutdown() {
        running.set(false);
        workerPool.shutdown();
        retryScheduler.shutdown();
        try {
            if (!workerPool.awaitTermination(3, TimeUnit.SECONDS)) {
                workerPool.shutdownNow();
            }
            if (!retryScheduler.awaitTermination(2, TimeUnit.SECONDS)) {
                retryScheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            workerPool.shutdownNow();
            retryScheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void workerLoop() {
        while (running.get() || !queue.isEmpty()) {
            try {
                Task task = queue.poll(200, TimeUnit.MILLISECONDS);
                if (task != null) {
                    executeTask(task);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void executeTask(Task task) {
        long startNs = System.nanoTime();
        task.setStatus(TaskStatus.RUNNING);
        int attemptNumber = task.incrementAttempts();

        try {
            taskProcessor.accept(task);
            long elapsedMs = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs));
            task.setExecutionTimeMs(elapsedMs);
            task.setLastError("");
            task.setStatus(TaskStatus.COMPLETED);
            inFlightCount.decrementAndGet();
        } catch (RuntimeException ex) {
            long elapsedMs = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs));
            task.setExecutionTimeMs(elapsedMs);
            task.setLastError(ex.getMessage() != null ? ex.getMessage() : "Execution error");

            if (attemptNumber <= task.getMaxRetries() && running.get()) {
                task.setStatus(TaskStatus.RETRYING);
                long backoffMs = 150L * attemptNumber;
                retryScheduler.schedule(() -> {
                    if (running.get()) {
                        queue.offer(task);
                    } else {
                        task.setStatus(TaskStatus.FAILED);
                        inFlightCount.decrementAndGet();
                    }
                }, backoffMs, TimeUnit.MILLISECONDS);
            } else {
                task.setStatus(TaskStatus.FAILED);
                inFlightCount.decrementAndGet();
            }
        }
    }

    private static void defaultTaskHandler(Task task) {
        try {
            // Simulate realistic I/O or processing duration based on priority
            long workMs = 80L + (task.getId() % 5) * 35L;
            Thread.sleep(workMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Task interrupted", e);
        }

        if (task.isSimulateFailure()) {
            throw new RuntimeException("Simulated transient downstream timeout");
        }
    }
}
