package com.taskflow.service;

import com.taskflow.engine.TaskWorkerEngine;
import com.taskflow.exception.InvalidTaskException;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.model.Task;
import com.taskflow.model.TaskPriority;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.InMemoryTaskRepository;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service layer coordinating validation, persistence, worker scheduling,
 * and Stream-based operational analytics.
 */
public class TaskService {

    private final InMemoryTaskRepository repository;
    private final TaskWorkerEngine engine;

    public TaskService(InMemoryTaskRepository repository, TaskWorkerEngine engine) {
        this.repository = repository;
        this.engine = engine;
    }

    public Task submitTask(String name, String payload, TaskPriority priority, int maxRetries, boolean simulateFailure) {
        if (name == null || name.trim().isEmpty()) {
            throw new InvalidTaskException("Task name must not be empty.");
        }
        if (maxRetries < 0 || maxRetries > 5) {
            throw new InvalidTaskException("maxRetries must be between 0 and 5.");
        }

        Task task = new Task(name, payload, priority, maxRetries, simulateFailure);
        repository.save(task);
        engine.enqueue(task);
        return task;
    }

    public Task getTaskOrThrow(long id) {
        return repository.findById(id)
            .orElseThrow(() -> new TaskNotFoundException(id));
    }

    public List<Task> getAllTasks() {
        return repository.findAll();
    }

    public List<Task> getTasksByStatus(TaskStatus status) {
        return repository.findAll()
            .stream()
            .filter(task -> task.getStatus() == status)
            .collect(Collectors.toList());
    }

    public Map<TaskStatus, Long> getStatusCounts() {
        Map<TaskStatus, Long> counts = new EnumMap<>(TaskStatus.class);
        for (TaskStatus status : TaskStatus.values()) {
            counts.put(status, 0L);
        }

        Map<TaskStatus, Long> grouped = repository.findAll()
            .stream()
            .collect(Collectors.groupingBy(Task::getStatus, Collectors.counting()));

        counts.putAll(grouped);
        return counts;
    }

    public double getAverageExecutionTimeMs() {
        return repository.findAll()
            .stream()
            .filter(t -> t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.FAILED)
            .mapToLong(Task::getExecutionTimeMs)
            .average()
            .orElse(0.0);
    }

    public String buildAnalyticsJson() {
        List<Task> all = repository.findAll();
        Map<TaskStatus, Long> counts = getStatusCounts();
        double avgMs = getAverageExecutionTimeMs();

        return String.format(
            "{\"total\":%d,\"queued\":%d,\"running\":%d,\"retrying\":%d,\"completed\":%d,\"failed\":%d,\"avgExecutionTimeMs\":%.2f,\"inFlight\":%d}",
            all.size(),
            counts.get(TaskStatus.QUEUED),
            counts.get(TaskStatus.RUNNING),
            counts.get(TaskStatus.RETRYING),
            counts.get(TaskStatus.COMPLETED),
            counts.get(TaskStatus.FAILED),
            avgMs,
            engine.getInFlightCount()
        );
    }

    public Path exportAuditCsv(Path destination) throws IOException {
        return repository.exportAuditCsv(destination);
    }
}
