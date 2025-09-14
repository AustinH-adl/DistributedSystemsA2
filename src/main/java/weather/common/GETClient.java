package weather.common;

import java.io.*;
import java.net.Socket;
import java.net.URL;
import java.util.*;
import com.google.gson.*;

/**
 * GETClient is a simple HTTP client for fetching weather data from an AggregationServer.
 * It supports optional station ID queries, retries with exponential backoff, and Lamport clock synchronization.
 */
public class GETClient {
    private static final int MAX_RETRIES = 5;

    private final String host;
    private final int port;
    private final Marshaller marshaller = new Marshaller();
    private final LamportClock lamportClock = new LamportClock();

    /**
     * Constructs a GETClient for a specific host and port.
     *
     * @param host the server host
     * @param port the server port
     */
    public GETClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Fetches weather data from the server.
     * Uses exponential backoff for retries on failures.
     * Supports fetching either all data or a specific station ID.
     *
     * @param stationId the optional station ID to query; null or blank fetches all stations
     */
    public void fetchWeather(String stationId) {
        int attempt = 0;
        boolean success = false;
        final int BASE_DELAY_MS = 500; // base delay in milliseconds

        while (attempt < MAX_RETRIES && !success) {
            attempt++;
            int localTime = lamportClock.increment();

            String request = buildGetRequest(host, stationId, localTime);
            String response;

            try (Socket socket = new Socket(host, port)) {
                OutputStream out = socket.getOutputStream();
                out.write(request.getBytes());
                out.flush();

                InputStream in = socket.getInputStream();
                response = readAll(in);
            } catch (IOException e) {
                System.err.println("No response from server: " + e.getMessage());
                if (attempt < MAX_RETRIES) {
                    exponentialBackoffSleep(attempt, BASE_DELAY_MS);
                    continue;
                } else {
                    System.err.println("Max retries reached. Aborting.");
                    return;
                }
            }

            if (response == null || response.isEmpty()) {
                System.err.println("Empty response from server.");
                if (attempt < MAX_RETRIES) {
                    exponentialBackoffSleep(attempt, BASE_DELAY_MS);
                    continue;
                } else {
                    System.err.println("Max retries reached. Aborting.");
                    return;
                }
            }

            String statusLine = response.split("\r\n")[0];
            switch (statusLine.split(" ")[1]) {
                case "200" -> {
                    int remoteTime = marshaller.extractLamportFromResponse(response);
                    lamportClock.update(remoteTime);

                    Map<String, Object> parsed = marshaller.parseHttpResponse(response);
                    marshaller.printFormatted(parsed);
                    success = true;
                }
                case "400" -> {
                    System.err.println("Client error 400 (Bad Request). Cannot retry.");
                    success = false;
                    break;
                }
                case "500" -> {
                    System.err.println("Server error 500. Retrying if attempts left.");
                    if (attempt < MAX_RETRIES) exponentialBackoffSleep(attempt, BASE_DELAY_MS);
                }
                default -> {
                    System.err.println("Unexpected response: " + statusLine);
                    success = false;
                    break;
                }
            }
        }

        if (!success) {
            System.err.println("All attempts failed. GETClient shutting down.");
        }
    }

    /**
     * Sleeps the current thread for an exponential backoff period.
     *
     * @param attempt the current retry attempt number
     * @param baseDelayMs the base delay in milliseconds
     */
    private void exponentialBackoffSleep(int attempt, int baseDelayMs) {
        int backoff = baseDelayMs * (int) Math.pow(2, attempt - 1);
        try {
            Thread.sleep(backoff);
        } catch (InterruptedException ignored) {}
    }

    /**
     * Builds the HTTP GET request string for the server.
     *
     * @param host the server host
     * @param stationId optional station ID; null or blank fetches all
     * @param lamportTime the current Lamport clock value
     * @return the complete HTTP GET request as a string
     */
    private String buildGetRequest(String host, String stationId, int lamportTime) {
        String path = "/weather.json";
        if (stationId != null && !stationId.isBlank()) {
            path += "?id=" + stationId;
        }

        return new StringBuilder()
                .append("GET ").append(path).append(" HTTP/1.1\r\n")
                .append("Host: ").append(host).append("\r\n")
                .append("User-Agent: GETClient/1.0\r\n")
                .append("Lamport-Clock: ").append(lamportTime).append("\r\n")
                .append("\r\n")
                .toString();
    }

    /**
     * Reads the full HTTP response from an InputStream.
     * Includes headers and body.
     *
     * @param in the InputStream to read from
     * @return the complete HTTP response as a string
     * @throws IOException if an I/O error occurs
     */
    private String readAll(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in));
        StringBuilder sb = new StringBuilder();
        String line;

        // Read headers
        while ((line = reader.readLine()) != null) {
            sb.append(line).append("\r\n");
            if (line.isEmpty()) break; // end of headers
        }

        // Extract content length
        String headers = sb.toString();
        int contentLength = 0;
        for (String h : headers.split("\r\n")) {
            if (h.toLowerCase().startsWith("content-length:")) {
                contentLength = Integer.parseInt(h.split(":")[1].trim());
            }
        }

        // Read body if present
        if (contentLength > 0) {
            char[] buf = new char[contentLength];
            int read = reader.read(buf);
            sb.append(new String(buf, 0, read));
        }

        return sb.toString();
    }

    /**
     * Main method for running GETClient from command line.
     * Prompts for server and optional station ID if not provided as arguments.
     *
     * @param args optional command line argument: server (host:port or http://host:port)
     */
    public static void main(String[] args) {
        String input;
        try (Scanner scanner = new Scanner(System.in)) {

            if (args.length == 1) {
                input = args[0];
            } else {
                System.out.print("Enter server (formats: http://host:port, host:port): ");
                input = scanner.nextLine().trim();
            }

            String host;
            int port;

            if (input.startsWith("http://") || input.startsWith("https://")) {
                URL url = new URL(input);
                host = url.getHost();
                port = url.getPort() == -1 ? 80 : url.getPort();
            } else {
                String[] parts = input.split(":");
                if (parts.length != 2) throw new IllegalArgumentException("Invalid server format: " + input);
                host = parts[0];
                port = Integer.parseInt(parts[1]);
            }

            System.out.print("Enter optional station ID (leave blank for all): ");
            String stationId = scanner.nextLine().trim();
            if (stationId.isBlank()) stationId = null;

            GETClient client = new GETClient(host, port);
            client.fetchWeather(stationId);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}