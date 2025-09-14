package weather.common;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * AggregationServer is a multithreaded HTTP server that aggregates weather data.
 * It supports GET and PUT requests, Lamport clock synchronization, task ordering,
 * and automatic expiry of stale entries.
 */
public class AggregationServer {

    /** Default server port if none is provided. */
    private static final int DEFAULT_PORT = 4567;

    private final int port;
    private final ServerSocket serverSocket;
    private final ExecutorService workerPool;
    private final PriorityBlockingQueue<RequestTask> taskQueue;
    private final DatastoreManager datastore;
    private final LamportClock lamport;
    private final AtomicLong arrivalSeq;
    private final Marshaller marshaller;
    private final ScheduledExecutorService expiryScheduler;

    /**
     * Constructs an AggregationServer on a specified port.
     *
     * @param port the port to listen on
     * @throws IOException if the ServerSocket cannot be created
     */
    public AggregationServer(int port) throws IOException {
        this.port = port;
        this.serverSocket = new ServerSocket(port);

        // Worker pool: 2x number of available processors
        this.workerPool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors() * 2);

        // Queue for Lamport-ordered tasks
        this.taskQueue = new PriorityBlockingQueue<>();

        // Persistent datastore for weather data
        this.datastore = new DatastoreManager("weather_store.json");

        // Lamport clock for ordering events
        this.lamport = new LamportClock();

        // Sequence number for arrival order
        this.arrivalSeq = new AtomicLong(0);

        this.marshaller = new Marshaller();

        // Scheduled executor for expiry of old entries
        this.expiryScheduler = Executors.newScheduledThreadPool(1);
    }

    /**
     * Starts the server: begins accepting connections, running worker threads,
     * applier thread, and expiry scheduler.
     */
    public void start() {
        System.out.println("AggregationServer starting on port " + port);

        // Start applier thread (single consumer that ensures Lamport ordering)
        Thread applier = new Thread(this::applierLoop, "ApplierThread");
        applier.setDaemon(true);
        applier.start();

        // Expiry scheduler: runs every second to check for stale entries
        expiryScheduler.scheduleAtFixedRate(this::runExpiry, 1, 1, TimeUnit.SECONDS);

        // Main server accept loop
        while (!serverSocket.isClosed()) {
            try {
                Socket clientSocket = serverSocket.accept();
                workerPool.submit(() -> handleConnection(clientSocket));
            } catch (IOException e) {
                if (serverSocket.isClosed()) break;
                e.printStackTrace();
            }
        }

        shutdown();
    }

    /**
     * Stops the server gracefully.
     * Closes the ServerSocket, which interrupts the accept() call in {@link #start()}.
     * Any client-handling threads continue until they finish naturally.
     */
    public void stop() {
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Handles a single client connection: parses the request, updates Lamport clock,
     * and enqueues the request as a task for ordered processing.
     *
     * @param socket the client socket
     */
    private void handleConnection(Socket socket) {
        try {
            InputStream in = socket.getInputStream();

            // Parse HTTP request
            HttpRequest req = marshaller.parseHttpRequest(in);

            // Update server Lamport clock from request header if available
            Integer remoteLamport = req.getLamportClock();
            if (remoteLamport != null) {
                lamport.update(remoteLamport);
            } else {
                lamport.increment();
            }

            long seq = arrivalSeq.incrementAndGet();
            int taskLamport = lamport.getTime();

            RequestTask task = new RequestTask(req, socket, taskLamport, seq);

            // Enqueue task for ordered processing by Lamport clock and arrival sequence
            taskQueue.put(task);

        } catch (IOException e) {
            // Failed to parse request (bad/malformed request)
            sendRawResponse(socket, 400, "Bad Request");
        } catch (Exception e) {
            sendRawResponse(socket, 500, "Internal Server Error");
        }
    }

    /**
     * Main loop of the applier thread: continuously takes tasks from the queue
     * and processes them in Lamport order.
     */
    private void applierLoop() {
        while (true) {
            try {
                RequestTask task = taskQueue.take(); // blocks until available
                processTask(task);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Processes a single request task, handling GET or PUT HTTP methods.
     *
     * @param task the request task to process
     */
    private void processTask(RequestTask task) {
        HttpRequest req = task.getRequest();
        Socket socket = task.getSocket();
        try (OutputStream out = socket.getOutputStream()) {

            // Sync server Lamport clock to task's Lamport time
            lamport.update(task.getLamport());

            if ("PUT".equalsIgnoreCase(req.getMethod())) {
                handlePut(req, socket, out);
            } else if ("GET".equalsIgnoreCase(req.getMethod())) {
                handleGet(req, socket, out);
            } else {
                // Unsupported HTTP method
                String resp = marshaller.buildRawResponse(
                        400,
                        "Bad Request (Only GET/PUT supported)",
                        null,
                        lamport.increment()
                );
                out.write(resp.getBytes(StandardCharsets.UTF_8));
                out.flush();
                socket.close();
            }

        } catch (IOException e) {
            System.err.println("[ERROR] I/O while processing task: " + e.getMessage());
        }
    }

    /**
     * Handles PUT requests: inserts or updates entries in the datastore.
     *
     * @param req the HTTP request
     * @param socket the client socket
     * @param out the output stream to write the response
     * @throws IOException if I/O error occurs
     */
    private void handlePut(HttpRequest req, Socket socket, OutputStream out) throws IOException {
        String body = req.getBody();

        // Return 204 No Content for empty PUT
        if (body == null || body.trim().isEmpty()) {
            String resp = marshaller.buildRawResponse(204, "No Content", null, lamport.increment());
            out.write(resp.getBytes(StandardCharsets.UTF_8));
            out.flush();
            socket.close();
            return;
        }

        JsonElement parsed = marshaller.parseJson(body);

        // Return 500 if body is not valid JSON
        if (parsed == null || !parsed.isJsonObject()) {
            String resp = marshaller.buildRawResponse(500, "Invalid JSON", null, lamport.increment());
            out.write(resp.getBytes(StandardCharsets.UTF_8));
            out.flush();
            socket.close();
            return;
        }

        JsonObject obj = parsed.getAsJsonObject();

        // Require "id" field
        if (!obj.has("id")) {
            String resp = marshaller.buildRawResponse(500, "Missing id", null, lamport.increment());
            out.write(resp.getBytes(StandardCharsets.UTF_8));
            out.flush();
            socket.close();
            return;
        }

        String id = obj.get("id").getAsString();

        boolean created;
        synchronized (datastore) {
            created = datastore.upsertEntry(id, obj);
            datastore.updateLastSeen(id, Instant.now().toEpochMilli());
            datastore.persist();
        }

        int status = created ? 201 : 200;
        String message = created ? "Created" : "Updated";

        JsonObject respBody = new JsonObject();
        respBody.addProperty("status", message);
        respBody.addProperty("id", id);

        String resp = marshaller.buildJsonResponse(status, "OK", respBody, lamport.increment());
        out.write(resp.getBytes(StandardCharsets.UTF_8));
        out.flush();
        socket.close();
    }

    /**
     * Handles GET requests: returns either full datastore or specific entry by ID.
     *
     * @param req the HTTP request
     * @param socket the client socket
     * @param out the output stream to write the response
     * @throws IOException if I/O error occurs
     */
    private void handleGet(HttpRequest req, Socket socket, OutputStream out) throws IOException {
        Map<String, String> params = req.getQueryParams();
        JsonObject feed;
        synchronized (datastore) {
            feed = datastore.getAllAsJson();
        }

        JsonObject respBody;
        if (params != null && params.containsKey("id")) {
            String requestedId = params.get("id");
            respBody = feed.has(requestedId) ? feed.getAsJsonObject(requestedId) : new JsonObject();
        } else {
            respBody = feed;
        }

        String resp = marshaller.buildJsonResponse(200, "OK", respBody, lamport.increment());
        out.write(resp.getBytes(StandardCharsets.UTF_8));
        out.flush();
        socket.close();
    }

    /**
     * Scheduled task to remove stale entries from the datastore.
     * Entries older than 30 seconds (magic number) are removed.
     */
    private void runExpiry() {
        final long EXPIRY_MILLIS = 30_000L; // 30 seconds
        long cutoff = Instant.now().toEpochMilli() - EXPIRY_MILLIS;
        boolean changed;
        synchronized (datastore) {
            changed = datastore.expireEntriesBefore(cutoff);
            if (changed) datastore.persist();
        }
    }

    /**
     * Sends a simple raw HTTP response to a client socket.
     *
     * @param socket the client socket
     * @param statusCode the HTTP status code
     * @param reason the reason phrase
     */
    private void sendRawResponse(Socket socket, int statusCode, String reason) {
        try {
            OutputStream out = socket.getOutputStream();
            String resp = marshaller.buildRawResponse(statusCode, reason, null, lamport.increment());
            out.write(resp.getBytes(StandardCharsets.UTF_8));
            out.flush();
            socket.close();
        } catch (IOException ignored) {}
    }

    /**
     * Shuts down the server: closes socket, worker pool, and expiry scheduler.
     */
    private void shutdown() {
        try {
            workerPool.shutdownNow();
            expiryScheduler.shutdownNow();
            serverSocket.close();
        } catch (IOException ignored) {}
    }

    /**
     * Main entry point for running the AggregationServer from command line.
     * Default port is 4567 if none provided.
     *
     * @param args optional port number
     * @throws IOException if the server cannot start
     */
    public static void main(String[] args) throws IOException {
        int port = DEFAULT_PORT;

        // Allow override of port via command line
        if (args.length == 1) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {}
        }

        AggregationServer server = new AggregationServer(port);
        server.start();
    }
}
