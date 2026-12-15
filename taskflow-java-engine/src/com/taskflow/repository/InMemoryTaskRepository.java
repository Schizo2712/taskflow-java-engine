package com.taskflow.repository;

import com.taskflow.model.Task;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Thread-safe repository backed by ConcurrentHashMap with NIO.2 CSV export support.
 */
public class InMemoryTaskRepository implements Repository<Task, Long> {

    private final Map<Long, Task> store = new ConcurrentHashMap<>();

    @Override
    public Task save(Task task) {
        store.put(task.getId(), task);
        return task;
    }

    @Override
    public Optional<Task> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<Task> findAll() {
        return store.values()
            .stream()
            .sorted(Comparator.comparingLong(Task::getId))
            .collect(Collectors.toList());
    }

    @Override
    public boolean deleteById(Long id) {
        return store.remove(id) != null;
    }

    /**
     * Exports all task execution records to a CSV file using Java NIO.2.
     */
    public Path exportAuditCsv(Path outputPath) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("id,name,priority,status,attempts,executionTimeMs,createdAt,lastError");

        for (Task task : findAll()) {
            lines.add(String.format(
                "%d,\"%s\",%s,%s,%d,%d,%s,\"%s\"",
                task.getId(),
                task.getName().replace("\"", "\"\""),
                task.getPriority().name(),
                task.getStatus().name(),
                task.getAttempts(),
                task.getExecutionTimeMs(),
                task.getCreatedAt().toString(),
                task.getLastError().replace("\"", "\"\"")
            ));
        }

        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }
        return Files.write(outputPath, lines, StandardCharsets.UTF_8);
    }
}
