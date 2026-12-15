# TaskFlow Engine — Multi-Threaded Priority Task Scheduler & REST API (Core Java)

A clean, production-inspired **Core & Advanced Java** project built with **Java 11+ standard libraries only** (zero external frameworks or JAR dependencies). Designed to demonstrate concurrency, OOP design patterns, Java Streams, NIO.2 file I/O, and embedded REST API development.

## Key Advanced Java Concepts Demonstrated

- **Multithreading & Concurrency (`java.util.concurrent`)**
  - `PriorityBlockingQueue<Task>` with custom `Comparable<Task>` priority + FIFO tie-breaking
  - `ExecutorService` fixed thread pool for parallel task execution
  - `ScheduledExecutorService` for non-blocking delayed retries (exponential backoff)
  - `ConcurrentHashMap`, `AtomicLong`, `AtomicInteger`, and `volatile` state visibility
- **OOP, Generics & Layered Architecture**
  - Generic `Repository<T, ID>` interface and `InMemoryTaskRepository`
  - Clean separation: `model` → `exception` → `repository` → `engine` → `service` → `api`
  - Custom domain exceptions (`InvalidTaskException`, `TaskNotFoundException`)
- **Java Streams & Functional API**
  - Real-time analytics via `Stream`, `Collectors.groupingBy`, `Optional`, and `Consumer<Task>`
- **Embedded HTTP REST API (`com.sun.net.httpserver.HttpServer`)**
  - `GET /` — API overview page
  - `GET /health` — Service health status
  - `GET /api/tasks` — List all tasks as JSON
  - `POST /api/tasks` — Submit a new task via JSON payload
  - `GET /api/stats` — Live Stream-computed analytics
- **Java NIO.2 File Persistence**
  - Exports task audit history to CSV (`output/tasks-audit.csv`) via `java.nio.file.Files`

## Project Structure

```text
taskflow-java-engine/
├── README.md
├── .gitignore
├── run.bat
└── src/
    └── com/taskflow/
        ├── Main.java
        ├── api/RestApiServer.java
        ├── engine/TaskWorkerEngine.java
        ├── exception/
        │   ├── InvalidTaskException.java
        │   └── TaskNotFoundException.java
        ├── model/
        │   ├── Task.java
        │   ├── TaskPriority.java
        │   └── TaskStatus.java
        ├── repository/
        │   ├── Repository.java
        │   └── InMemoryTaskRepository.java
        ├── service/TaskService.java
        └── test/TaskFlowTest.java
```

## How to Compile, Test & Run (Requires JDK 11+)

### Option 1: Windows One-Click Script
Run `run.bat` (compiles, runs unit tests, and launches CLI + REST API on `http://localhost:8080`).

### Option 2: Manual Commands
```bash
mkdir out
javac -d out src/com/taskflow/model/*.java src/com/taskflow/exception/*.java src/com/taskflow/repository/*.java src/com/taskflow/engine/*.java src/com/taskflow/service/*.java src/com/taskflow/api/*.java src/com/taskflow/Main.java src/com/taskflow/test/TaskFlowTest.java

# Run unit tests
java -cp out com.taskflow.test.TaskFlowTest

# Run automated demo mode
java -cp out com.taskflow.Main --demo

# Or run interactive CLI + REST API (http://localhost:8080)
java -cp out com.taskflow.Main
```

### Sample REST Request (`curl`)
```bash
curl -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"Send Welcome Email\",\"priority\":\"HIGH\",\"maxRetries\":2}"
```
