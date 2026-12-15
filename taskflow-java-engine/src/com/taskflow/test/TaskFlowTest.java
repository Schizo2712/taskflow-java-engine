package com.taskflow.test;

import com.taskflow.engine.TaskWorkerEngine;
import com.taskflow.exception.InvalidTaskException;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.model.Task;
import com.taskflow.model.TaskPriority;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.InMemoryTaskRepository;
import com.taskflow.service.TaskService;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.PriorityBlockingQueue;

/**
 * Self-contained unit test suite (zero external JUnit JARs required).
 * Run with: java -cp out com.taskflow.test.TaskFlowTest
 */
public class TaskFlowTest {

    public static void main(String[] args) throws Exception {
        testPriorityOrdering();
        testValidationAndNotFoundExceptions();
        testRetryAndCompletionLifecycle();
        testCsvAuditExport();
        System.out.println("ALL TESTS PASSED!");
    }

    private static void testPriorityOrdering() {
        PriorityBlockingQueue<Task> queue = new PriorityBlockingQueue<>();
        Task low = new Task("Low Task", "", TaskPriority.LOW, 0, false);
        Task critical = new Task("Critical Task", "", TaskPriority.CRITICAL, 0, false);
        Task medium = new Task("Medium Task", "", TaskPriority.MEDIUM, 0, false);

        queue.offer(low);
        queue.offer(medium);
        queue.offer(critical);

        assertEquals(TaskPriority.CRITICAL, queue.poll().getPriority(), "CRITICAL should dequeue first");
        assertEquals(TaskPriority.MEDIUM, queue.poll().getPriority(), "MEDIUM should dequeue second");
        assertEquals(TaskPriority.LOW, queue.poll().getPriority(), "LOW should dequeue last");
    }

    private static void testValidationAndNotFoundExceptions() {
        InMemoryTaskRepository repo = new InMemoryTaskRepository();
        TaskWorkerEngine engine = new TaskWorkerEngine(1);
        TaskService service = new TaskService(repo, engine);

        boolean threwInvalid = false;
        try {
            service.submitTask("   ", "", TaskPriority.HIGH, 1, false);
        } catch (InvalidTaskException expected) {
            threwInvalid = true;
        }
        assertTrue(threwInvalid, "Empty task name should throw InvalidTaskException");

        boolean threwNotFound = false;
        try {
            service.getTaskOrThrow(99999L);
        } catch (TaskNotFoundException expected) {
            threwNotFound = true;
        }
        assertTrue(threwNotFound, "Missing ID should throw TaskNotFoundException");
        engine.shutdown();
    }

    private static void testRetryAndCompletionLifecycle() throws Exception {
        List<String> executedOrder = Collections.synchronizedList(new ArrayList<>());
        InMemoryTaskRepository repo = new InMemoryTaskRepository();
        TaskWorkerEngine engine = new TaskWorkerEngine(2, task -> {
            executedOrder.add(task.getName());
            if (task.isSimulateFailure()) {
                throw new RuntimeException("Simulated error");
            }
        });

        engine.start();
        TaskService service = new TaskService(repo, engine);

        Task okTask = service.submitTask("Send Receipt", "id=10", TaskPriority.HIGH, 1, false);
        Task failingTask = service.submitTask("Broken Webhook", "id=20", TaskPriority.LOW, 2, true);

        boolean idle = engine.awaitIdle(4000);
        engine.shutdown();

        assertTrue(idle, "Engine should become idle within timeout");
        assertEquals(TaskStatus.COMPLETED, okTask.getStatus(), "Valid task should complete");
        assertEquals(1, okTask.getAttempts(), "Valid task should run once");

        assertEquals(TaskStatus.FAILED, failingTask.getStatus(), "Failing task should end in FAILED");
        assertEquals(3, failingTask.getAttempts(), "1 initial attempt + 2 retries = 3 attempts");

        Map<TaskStatus, Long> counts = service.getStatusCounts();
        assertEquals(1L, counts.get(TaskStatus.COMPLETED), "Completed count should be 1");
        assertEquals(1L, counts.get(TaskStatus.FAILED), "Failed count should be 1");
    }

    private static void testCsvAuditExport() throws Exception {
        InMemoryTaskRepository repo = new InMemoryTaskRepository();
        Task task = new Task("Audit Sample", "ok", TaskPriority.MEDIUM, 0, false);
        task.setStatus(TaskStatus.COMPLETED);
        repo.save(task);

        Path tempCsv = Files.createTempFile("taskflow-test-", ".csv");
        repo.exportAuditCsv(tempCsv);

        String content = Files.readString(tempCsv);
        assertTrue(content.contains("Audit Sample"), "CSV should contain task name");
        assertTrue(content.contains("COMPLETED"), "CSV should contain status");
        Files.deleteIfExists(tempCsv);
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " | Expected: " + expected + ", Actual: " + actual);
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
