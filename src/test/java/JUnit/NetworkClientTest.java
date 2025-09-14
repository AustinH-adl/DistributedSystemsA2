package JUnit;

import org.junit.jupiter.api.Test;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.Executors;
import weather.common.NetworkClient;

import static org.junit.jupiter.api.Assertions.*;

class NetworkClientTest {

    @Test
    void testSendRequest() throws Exception {
        // Start a server response
        try (ServerSocket server = new ServerSocket(0)) { // Pick free port
            int port = server.getLocalPort();

            Executors.newSingleThreadExecutor().submit(() -> {
                try (Socket clientSocket = server.accept();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                     BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(clientSocket.getOutputStream()))) {

                    // Read request from client
                    String request = reader.readLine();
                    assertEquals("HELLO", request);

                    // Send response
                    writer.write("WORLD\n");
                    writer.flush();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            });

            NetworkClient client = new NetworkClient("localhost", port);
            String response = client.sendRequest("HELLO\n");

            assertTrue(response.contains("WORLD"));
        }
    }

    @Test
    void testSendRequestEmptyResponse() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();

            Executors.newSingleThreadExecutor().submit(() -> {
                try (Socket clientSocket = server.accept()) {
                    // Do nothing, just close connection
                } catch (IOException e) {
                    e.printStackTrace();
                }
            });

            NetworkClient client = new NetworkClient("localhost", port);
            String response = client.sendRequest("PING\n");

            assertEquals("", response); // no data returned
        }
    }
}
