package com.taskflow.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.taskflow.exception.InvalidTaskException;
import com.taskflow.model.Task;
import com.taskflow.model.TaskPriority;
import com.taskflow.service.TaskService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Lightweight embedded REST API server using the JDK's built-in HttpServer.
 * Endpoints:
 *   GET  /           -> API status overview
 *   GET  /health     -> Health check JSON
 *   GET  /api/tasks  -> List all tasks as JSON
 *   POST /api/tasks  -> Submit a new task via JSON body
 *   GET  /api/stats  -> Stream-computed execution metrics JSON
 */
public class RestApiServer {

    private static final Pattern JSON_STRING_FIELD = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern JSON_NUMBER_FIELD = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*(\\d+)");

    private final HttpServer server;
    private final TaskService taskService;
    private final int port;

    public RestApiServer(int port, TaskService taskService) throws IOException {
        this.port = port;
        this.taskService = taskService;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.setExecutor(Executors.newFixedThreadPool(4));
        registerRoutes();
    }

    private void registerRoutes() {
        server.createContext("/", this::handleRoot);
        server.createContext("/health", this::handleHealth);
        server.createContext("/api/tasks", this::handleTasks);
        server.createContext("/api/stats", this::handleStats);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return port;
    }

    private void handleRoot(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        String html = "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>TaskFlow Engine API</title>"
            + "<style>body{font-family:system-ui,sans-serif;max-width:720px;margin:40px auto;padding:0 16px;line-height:1.6}"
            + "code{background:#f1f5f9;padding:2px 6px;border-radius:4px}</style></head><body>"
            + "<h1>TaskFlow Engine — Java REST API</h1>"
            + "<p>Multi-threaded priority task scheduler running on embedded JDK <code>HttpServer</code>.</p>"
            + "<ul>"
            + "<li><a href='/health'>GET /health</a></li>"
            + "<li><a href='/api/tasks'>GET /api/tasks</a></li>"
            + "<li><a href='/api/stats'>GET /api/stats</a></li>"
            + "<li><code>POST /api/tasks</code> — Body: <code>{\"name\":\"Invoice Sync\",\"priority\":\"HIGH\",\"maxRetries\":2}</code></li>"
            + "</ul></body></html>";

        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        sendJson(exchange, 200, "{\"status\":\"UP\",\"service\":\"taskflow-engine\"}");
    }

    private void handleStats(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        sendJson(exchange, 200, taskService.buildAnalyticsJson());
    }

    private void handleTasks(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equalsIgnoreCase(method)) {
            List<Task> tasks = taskService.getAllTasks();
            String jsonArray = "[" + tasks.stream()
                .map(Task::toJson)
                .collect(Collectors.joining(",")) + "]";
            sendJson(exchange, 200, jsonArray);
            return;
        }

        if ("POST".equalsIgnoreCase(method)) {
            String body = readBody(exchange.getRequestBody());
            try {
                String name = extractStringField(body, "name");
                String payload = extractStringField(body, "payload");
                String priorityRaw = extractStringField(body, "priority");
                int maxRetries = extractIntField(body, "maxRetries", 1);

                TaskPriority priority = TaskPriority.MEDIUM;
                if (priorityRaw != null && !priorityRaw.isEmpty()) {
                    priority = TaskPriority.valueOf(priorityRaw.toUpperCase());
                }

                Task created = taskService.submitTask(name, payload, priority, maxRetries, false);
                sendJson(exchange, 201, created.toJson());
            } catch (InvalidTaskException | IllegalArgumentException ex) {
                sendJson(exchange, 400, "{\"error\":\"" + ex.getMessage().replace("\"", "'") + "\"}");
            }
            return;
        }

        sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
    }

    private static String readBody(InputStream is) throws IOException {
        byte[] buffer = is.readAllBytes();
        return new String(buffer, StandardCharsets.UTF_8);
    }

    private static String extractStringField(String json, String key) {
        Matcher matcher = JSON_STRING_FIELD.matcher(json);
        while (matcher.find()) {
            if (key.equals(matcher.group(1))) {
                return matcher.group(2);
            }
        }
        return "";
    }

    private static int extractIntField(String json, String key, int defaultValue) {
        Matcher matcher = JSON_NUMBER_FIELD.matcher(json);
        while (matcher.find()) {
            if (key.equals(matcher.group(1))) {
                return Integer.parseInt(matcher.group(2));
            }
        }
        return defaultValue;
    }

    private static void sendJson(HttpExchange exchange, int statusCode, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
