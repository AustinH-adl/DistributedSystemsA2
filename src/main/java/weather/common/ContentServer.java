package weather.common;

import java.io.*;
import java.net.*;
import java.util.*;

/**
 * ContentServer continuously reads a weather data file and sends updates
 * to a remote server via HTTP PUT requests at a fixed interval.
 * Supports Lamport clock synchronization and exponential backoff retries.
 */
public class ContentServer {

    /** Maximum number of retries for each HTTP request. */
    private static final int MAX_RETRIES = 5;

    /** Base delay (milliseconds) for exponential backoff between retries. */
    private static final int BASE_DELAY_MS = 500;

    /** Interval (milliseconds) between each update to the server. */
    private static final int UPDATE_INTERVAL_MS = 5000;

    /**
     * Main entry point for the ContentServer program.
     * Prompts user for server, port, and local weather data file, then continuously
     * sends PUT requests with the file data every 5 seconds.
     *
     * @param args command line arguments (none used in this program)
     */
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {

            // Prompt user for server:port
            System.out.print("Enter server (host:port): ");
            String serverPort = scanner.nextLine().trim();
            String[] hostPort = serverPort.split(":");
            String host = hostPort[0];
            int port = Integer.parseInt(hostPort[1]);

            // Prompt user for local weather data file path
            FileReaderComponent reader = new FileReaderComponent();
            Map<String, String> data = null;

            while (true) {
                System.out.print("Enter path to weather data file: ");
                String filePath = scanner.nextLine().trim();

                try {
                    data = reader.readFile(filePath);

                    // Ensure file contains required "id" field
                    if (!data.containsKey("id")) {
                        throw new IllegalArgumentException("Feed missing required 'id' field");
                    }
                    break; // valid file
                } catch (Exception e) {
                    System.out.println("[INFO] Please enter a valid file path.");
                }
            }

            // Convert file data to JSON payload
            Marshaller marshaller = new Marshaller();
            String jsonBody = marshaller.mapToJson(data);

            NetworkClient netClient = new NetworkClient(host, port);
            LamportClock clock = new LamportClock();

            // Continuous update loop every UPDATE_INTERVAL_MS (5 seconds)
            while (true) {
                int attempt = 0;
                boolean success = false;

                // Retry loop for network failures or server errors
                while (attempt < MAX_RETRIES && !success) {
                    attempt++;
                    int timestamp = clock.increment();

                    // Build HTTP PUT request with current Lamport timestamp
                    String httpRequest = marshaller.buildPutRequest(host, jsonBody, timestamp);

                    String response;
                    try {
                        response = netClient.sendRequest(httpRequest);
                    } catch (IOException e) {
                        System.err.println("[ERROR] No response from server: " + e.getMessage());
                        break; // network failure: exit retry loop, try next interval
                    }

                    if (response == null || response.isEmpty()) {
                        System.err.println("[ERROR] Empty response from server.");
                        break; // empty response: exit retry loop
                    }

                    String statusLine = response.split("\r\n")[0];

                    // Handle HTTP response status codes
                    switch (statusLine.split(" ")[1]) {
                        case "200", "201" -> {
                            System.out.println("[INFO] Data successfully stored/updated on attempt " + attempt);
                            int newTime = marshaller.extractLamportFromResponse(response);
                            clock.update(newTime); // synchronize Lamport clock
                            success = true;
                        }
                        case "204" -> {
                            System.out.println("[WARN] Server returned 204 No Content (nothing to store).");
                            break; // no content: exit retry loop
                        }
                        case "400" -> {
                            System.err.println("[ERROR] Client error 400 (Bad Request). Cannot retry.");
                            break; // bad request: exit retry loop
                        }
                        case "500" -> {
                            System.err.println("[ERROR] Server error 500. Will retry on next interval.");
                            break; // server error: exit retry loop, retry next interval
                        }
                        default -> {
                            System.err.println("[WARN] Unexpected response: " + statusLine);
                            break; // unexpected: exit retry loop
                        }
                    }
                }

                // Wait UPDATE_INTERVAL_MS (5 seconds) before sending next update
                Thread.sleep(UPDATE_INTERVAL_MS);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
