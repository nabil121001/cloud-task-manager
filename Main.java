import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * Cloud Task Manager - a small web application using only the Java 21 standard library.
 *
 * GET    /api/tasks              list all tasks as JSON
 * POST   /api/tasks              add a task (the request body is the task title)
 * PUT    /api/tasks/{id}/toggle  switch a task between pending and completed
 * DELETE /api/tasks/{id}         delete a task
 * Every other address serves the web page files from the "web" folder.
 */
public class Main {

    static final int PORT = 8080;
    static final int MAX_TITLE_LENGTH = 200;
    static final int MAX_BODY_BYTES = 4096;

    // Relative paths, so the program works on any machine.
    static final Path WEB_FOLDER = Path.of("web");
    static final Path DATA_FILE = Path.of("data", "tasks.txt");

    /** One task. A record is a short way to write a class that only holds data. */
    record Task(int id, boolean completed, String createdAt, String title) {}

    static final List<Task> tasks = new ArrayList<>();

    public static void main(String[] args) throws IOException {
        loadTasks();

        // 0.0.0.0 means "accept connections on every network interface".
        // With "localhost" only, the app could not be reached through the AWS public IP.
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), 0);
        server.createContext("/api/tasks", Main::handleApi);
        server.createContext("/", Main::handleWebPage);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("Cloud Task Manager is running on port " + PORT);
        System.out.println("Open http://localhost:" + PORT + " in a browser");
        System.out.println("Press Ctrl+C to stop the server");
    }

    // ---------- API ----------

    static void handleApi(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            // "/api/tasks/5/toggle" splits into ["", "api", "tasks", "5", "toggle"]
            String[] parts = exchange.getRequestURI().getPath().split("/");

            if (method.equals("GET") && parts.length == 3) {
                sendJson(exchange, 200, tasksToJson());
            } else if (method.equals("POST") && parts.length == 3) {
                addTask(exchange);
            } else if (method.equals("PUT") && parts.length == 5 && parts[4].equals("toggle")) {
                sendResult(exchange, toggleTask(Integer.parseInt(parts[3])));
            } else if (method.equals("DELETE") && parts.length == 4) {
                sendResult(exchange, deleteTask(Integer.parseInt(parts[3])));
            } else {
                sendJson(exchange, 404, "{\"error\":\"Unknown request\"}");
            }
        } catch (NumberFormatException e) {
            sendJson(exchange, 400, "{\"error\":\"Task id must be a number\"}");
        } catch (IOException e) {
            System.err.println("Request failed: " + e);
            sendJson(exchange, 500, "{\"error\":\"The server could not save the task\"}");
        } finally {
            exchange.close();
        }
    }

    static void addTask(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES);
        // Tabs and line breaks separate values in the data file, so replace them with spaces.
        String title = new String(body, StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}]+", " ").trim();

        if (title.isEmpty() || title.length() > MAX_TITLE_LENGTH) {
            sendJson(exchange, 400, "{\"error\":\"Title must be 1 to " + MAX_TITLE_LENGTH + " characters\"}");
            return;
        }
        synchronized (tasks) {
            int nextId = tasks.stream().mapToInt(Task::id).max().orElse(0) + 1;
            String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            tasks.add(new Task(nextId, false, now, title));
            saveTasks();
        }
        sendJson(exchange, 201, tasksToJson());
    }

    static boolean toggleTask(int id) throws IOException {
        // Many requests can arrive at once; synchronized lets only one change the list at a time.
        synchronized (tasks) {
            for (int i = 0; i < tasks.size(); i++) {
                Task t = tasks.get(i);
                if (t.id() == id) {
                    tasks.set(i, new Task(t.id(), !t.completed(), t.createdAt(), t.title()));
                    saveTasks();
                    return true;
                }
            }
            return false;
        }
    }

    static boolean deleteTask(int id) throws IOException {
        synchronized (tasks) {
            boolean removed = tasks.removeIf(t -> t.id() == id);
            if (removed) saveTasks();
            return removed;
        }
    }

    // ---------- File storage: one task per line, values separated by tabs ----------

    static void loadTasks() throws IOException {
        if (!Files.exists(DATA_FILE)) return;
        for (String line : Files.readAllLines(DATA_FILE)) {
            String[] p = line.split("\t", 4);
            if (p.length == 4) {
                tasks.add(new Task(Integer.parseInt(p[0]), Boolean.parseBoolean(p[1]), p[2], p[3]));
            }
        }
    }

    static void saveTasks() throws IOException {
        List<String> lines = new ArrayList<>();
        for (Task t : tasks) {
            lines.add(t.id() + "\t" + t.completed() + "\t" + t.createdAt() + "\t" + t.title());
        }
        Files.createDirectories(DATA_FILE.getParent());
        // Write a temporary file first, so a crash cannot leave a half-written data file.
        Path temporary = DATA_FILE.resolveSibling("tasks.tmp");
        Files.write(temporary, lines);
        Files.move(temporary, DATA_FILE, StandardCopyOption.REPLACE_EXISTING);
    }

    // ---------- JSON ----------

    static String tasksToJson() {
        List<String> items = new ArrayList<>();
        synchronized (tasks) {
            for (Task t : tasks) {
                items.add("{\"id\":" + t.id()
                        + ",\"completed\":" + t.completed()
                        + ",\"createdAt\":\"" + t.createdAt() + "\""
                        + ",\"title\":\"" + escapeJson(t.title()) + "\"}");
            }
        }
        return "[" + String.join(",", items) + "]";
    }

    static String escapeJson(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    // ---------- Web page files and responses ----------

    static void handleWebPage(HttpExchange exchange) throws IOException {
        // Only these three files can be requested, so nobody can read other files on the server.
        switch (exchange.getRequestURI().getPath()) {
            case "/", "/index.html" -> sendFile(exchange, "index.html", "text/html");
            case "/style.css" -> sendFile(exchange, "style.css", "text/css");
            case "/app.js" -> sendFile(exchange, "app.js", "text/javascript");
            default -> send(exchange, 404, "text/plain", "Page not found".getBytes(StandardCharsets.UTF_8));
        }
    }

    static void sendFile(HttpExchange exchange, String name, String type) throws IOException {
        Path file = WEB_FOLDER.resolve(name);
        if (Files.exists(file)) {
            send(exchange, 200, type, Files.readAllBytes(file));
        } else {
            String message = "Missing file " + file + ". Start the program from the cloud-task-manager folder.";
            send(exchange, 500, "text/plain", message.getBytes(StandardCharsets.UTF_8));
        }
    }

    static void sendResult(HttpExchange exchange, boolean found) throws IOException {
        if (found) sendJson(exchange, 200, tasksToJson());
        else sendJson(exchange, 404, "{\"error\":\"Task not found\"}");
    }

    static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        send(exchange, status, "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    static void send(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
