package com.taskflow;

import com.taskflow.api.RestApiServer;
import com.taskflow.engine.TaskWorkerEngine;
import com.taskflow.exception.InvalidTaskException;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.model.Task;
import com.taskflow.model.TaskPriority;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.InMemoryTaskRepository;
import com.taskflow.service.TaskService;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Scanner;

/**
 * Entry point for TaskFlow Engine.
 * Supports:
 * - Interactive CLI mode (default) + live REST API on http://localhost:8080
 * - Automated non-interactive demo mode: pass "--demo"
 */
public class Main {

    public static void main(String[] args) {
        InMemoryTaskRepository repository = new InMemoryTaskRepository();
        TaskWorkerEngine engine = new TaskWorkerEngine(3);
        TaskService service = new TaskService(repository, engine);
        engine.start();

        RestApiServer apiServer = startApiQuietly(8080, service);

        if (args.length > 0 && "--demo".equalsIgnoreCase(args[0])) {
            runDemoBatch(service, engine);
            shutdownAll(engine, apiServer);
            return;
        }

        runInteractiveCli(service, engine, apiServer);
        shutdownAll(engine, apiServer);
    }

    private static RestApiServer startApiQuietly(int port, TaskService service) {
        try {
            RestApiServer server = new RestApiServer(port, service);
            server.start();
            System.out.println("[API] Embedded REST server started at http://localhost:" + port);
            return server;
        } catch (IOException e) {
            System.out.println("[API] Could not bind port " + port + " (" + e.getMessage() + "). Continuing in CLI mode.");
            return null;
        }
    }

    private static void runDemoBatch(TaskService service, TaskWorkerEngine engine) {
        System.out.println("=== TaskFlow Engine: Automated Priority & Retry Demo ===");
        service.submitTask("Generate Monthly Report", "tenant=acme", TaskPriority.LOW, 1, false);
        service.submitTask("Security Alert Notification", "user=admin", TaskPriority.CRITICAL, 2, false);
        service.submitTask("Sync Customer Invoices", "batch=42", TaskPriority.HIGH, 1, false);
        service.submitTask("External Payment Webhook", "tx=991", TaskPriority.MEDIUM, 2, true);

        try {
            engine.awaitIdle(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        printAllTasks(service.getAllTasks());
        System.out.println("Analytics: " + service.buildAnalyticsJson());
        exportCsv(service);
    }

    private static void runInteractiveCli(TaskService service, TaskWorkerEngine engine, RestApiServer apiServer) {
        Scanner scanner = new Scanner(System.in);
        boolean active = true;

        System.out.println("\n=== Welcome to TaskFlow Engine (Java Multithreaded Scheduler) ===");
        while (active) {
            System.out.println("\nChoose an option:");
            System.out.println("  1. Submit a new task");
            System.out.println("  2. Run sample priority & retry batch");
            System.out.println("  3. View all tasks");
            System.out.println("  4. Inspect task by ID");
            System.out.println("  5. View Stream analytics summary");
            System.out.println("  6. Export audit log to CSV");
            System.out.println("  0. Exit");
            System.out.print("Enter choice: ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1":
                    handleSubmitPrompt(scanner, service);
                    break;
                case "2":
                    runDemoBatch(service, engine);
                    break;
                case "3":
                    printAllTasks(service.getAllTasks());
                    break;
                case "4":
                    handleInspectPrompt(scanner, service);
                    break;
                case "5":
                    System.out.println("Analytics JSON: " + service.buildAnalyticsJson());
                    break;
                case "6":
                    exportCsv(service);
                    break;
                case "0":
                    active = false;
                    break;
                default:
                    System.out.println("Invalid option. Please enter 0-6.");
            }
        }
        scanner.close();
    }

    private static void handleSubmitPrompt(Scanner scanner, TaskService service) {
        try {
            System.out.print("Task name: ");
            String name = scanner.nextLine();

            System.out.print("Payload (optional): ");
            String payload = scanner.nextLine();

            System.out.print("Priority (LOW, MEDIUM, HIGH, CRITICAL): ");
            TaskPriority priority = TaskPriority.valueOf(scanner.nextLine().trim().toUpperCase());

            System.out.print("Max retries (0-5): ");
            int retries = Integer.parseInt(scanner.nextLine().trim());

            System.out.print("Simulate failure to test retries? (y/n): ");
            boolean fail = "y".equalsIgnoreCase(scanner.nextLine().trim());

            Task task = service.submitTask(name, payload, priority, retries, fail);
            System.out.println("Submitted: " + task);
        } catch (InvalidTaskException | IllegalArgumentException ex) {
            System.out.println("Validation error: " + ex.getMessage());
        }
    }

    private static void handleInspectPrompt(Scanner scanner, TaskService service) {
        try {
            System.out.print("Enter Task ID: ");
            long id = Long.parseLong(scanner.nextLine().trim());
            Task task = service.getTaskOrThrow(id);
            System.out.println(task);
            if (!task.getLastError().isEmpty()) {
                System.out.println("  Last Error: " + task.getLastError());
            }
        } catch (NumberFormatException e) {
            System.out.println("Please enter a valid numeric Task ID.");
        } catch (TaskNotFoundException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void printAllTasks(List<Task> tasks) {
        if (tasks.isEmpty()) {
            System.out.println("No tasks submitted yet.");
            return;
        }
        System.out.println("\n--- Task Queue History ---");
        for (Task t : tasks) {
            System.out.println("  " + t + (t.getStatus() == TaskStatus.FAILED ? " | Error: " + t.getLastError() : ""));
        }
    }

    private static void exportCsv(TaskService service) {
        try {
            Path path = service.exportAuditCsv(Paths.get("output", "tasks-audit.csv"));
            System.out.println("Exported audit CSV to: " + path.toAbsolutePath());
        } catch (IOException e) {
            System.out.println("Failed to export CSV: " + e.getMessage());
        }
    }

    private static void shutdownAll(TaskWorkerEngine engine, RestApiServer apiServer) {
        System.out.println("Shutting down TaskFlow Engine...");
        engine.shutdown();
        if (apiServer != null) {
            apiServer.stop();
        }
        System.out.println("Goodbye!");
    }
}
