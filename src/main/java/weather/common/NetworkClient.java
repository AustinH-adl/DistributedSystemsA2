package weather.common;

import java.io.*;
import java.net.*;

/**
 * NetworkClient is a simple TCP client for sending raw HTTP requests
 * to a server and reading the full response.
 * <p>
 * This class is used by the ContentServer and GETClient to send requests
 * without relying on higher-level HTTP libraries.
 */
public class NetworkClient {
    private final String host;
    private final int port;

    /**
     * Constructs a NetworkClient for a given host and port.
     *
     * @param host the server host (e.g., "localhost")
     * @param port the server port (e.g., 8080)
     */
    public NetworkClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Sends a raw HTTP request to the configured host and port, then reads the full response.
     *
     * @param request the full HTTP request string (including headers and body)
     * @return the full HTTP response as a string, including headers and body
     * @throws IOException if a network error occurs
     */
    public String sendRequest(String request) throws IOException {
        try (Socket socket = new Socket(host, port);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            // Send the HTTP request
            writer.write(request);
            writer.flush();

            // Read the HTTP response
            StringBuilder response = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                response.append(line).append("\r\n");
            }

            return response.toString();
        }
    }
}
