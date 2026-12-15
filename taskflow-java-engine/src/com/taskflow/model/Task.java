package com.taskflow.model;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Domain model representing a unit of work processed by TaskWorkerEngine.
 * Implements Comparable so PriorityBlockingQueue schedules higher priority
 * tasks first, breaking ties in FIFO creation order.
 */
public class Task implements Comparable<Task> {

    private static final AtomicLong SEQUENCE_GEN = new AtomicLong(1);

    private final long id;
    private final String name;
    private final String payload;
    private final TaskPriority priority;
    private final int maxRetries;
    private final Instant createdAt;
    private final boolean simulateFailure;

    private volatile TaskStatus status;
    private volatile int attempts;
    private volatile long executionTimeMs;
    private volatile String lastError;

    public Task(String name, String payload, TaskPriority priority, int maxRetries, boolean simulateFailure) {
        this.id = SEQUENCE_GEN.getAndIncrement();
        this.name = Objects.requireNonNull(name, "Task name cannot be null").trim();
        this.payload = payload == null ? "" : payload.trim();
        this.priority = priority == null ? TaskPriority.MEDIUM : priority;
        this.maxRetries = Math.max(0, maxRetries);
        this.simulateFailure = simulateFailure;
        this.createdAt = Instant.now();
        this.status = TaskStatus.QUEUED;
        this.attempts = 0;
        this.executionTimeMs = 0L;
        this.lastError = "";
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPayload() {
        return payload;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isSimulateFailure() {
        return simulateFailure;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public int getAttempts() {
        return attempts;
    }

    public int incrementAttempts() {
        this.attempts += 1;
        return this.attempts;
    }

    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    public void setExecutionTimeMs(long executionTimeMs) {
        this.executionTimeMs = executionTimeMs;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError == null ? "" : lastError;
    }

    @Override
    public int compareTo(Task other) {
        // Higher priority weight comes first
        int weightCompare = Integer.compare(other.priority.getWeight(), this.priority.getWeight());
        if (weightCompare != 0) {
            return weightCompare;
        }
        // Tie-breaker: smaller ID (older task) comes first
        return Long.compare(this.id, other.id);
    }

    public String toJson() {
        return String.format(
            "{\"id\":%d,\"name\":\"%s\",\"priority\":\"%s\",\"status\":\"%s\",\"attempts\":%d,\"maxRetries\":%d,\"executionTimeMs\":%d,\"createdAt\":\"%s\"}",
            id,
            escapeJson(name),
            priority.name(),
            status.name(),
            attempts,
            maxRetries,
            executionTimeMs,
            createdAt.toString()
        );
    }

    private String escapeJson(String text) {
        return text
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    @Override
    public String toString() {
        return String.format(
            "Task{id=%d, name='%s', priority=%s, status=%s, attempts=%d/%d, time=%dms}",
            id, name, priority, status, attempts, maxRetries + 1, executionTimeMs
        );
    }
}
