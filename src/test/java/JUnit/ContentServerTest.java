package JUnit;

import org.junit.jupiter.api.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import weather.common.ContentServer;

public class ContentServerTest {

    private static ServerSocket serverSocket;
    private static ExecutorService executor;

    @BeforeAll
    public static void startMockServer() throws IOException {
        serverSocket = new ServerSocket(12345);
        executor = Executors.newSingleThreadExecutor();

        executor.submit(() -> {
            try {
                while (!serverSocket.isClosed()) {
                    Socket client = serverSocket.accept();
                    handleClient(client);
                }
            } catch (IOException ignored) {}
        });
    }

    private static void handleClient(Socket client) {
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(client.getOutputStream()));
             BufferedReader reader = new BufferedReader(new InputStreamReader(client.getInputStream()))) {

            // Read the HTTP request
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                // consume headers
            }

            // Respond with simple JSON and Lamport-Clock header
            String response = "HTTP/1.1 200 OK\r\n" +
                    "Content-Length: 13\r\n" +
                    "Lamport-Clock: 5\r\n\r\n" +
                    "{\"a\":1,\"b\":2}";
            writer.write(response);
            writer.flush();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @AfterAll
    public static void stopMockServer() throws IOException {
        if (serverSocket != null && !serverSocket.isClosed()) {
            serverSocket.close();
        }
        if (executor != null && !executor.isShutdown()) {
            executor.shutdownNow();
        }
    }

    @Test
    public void testContentServerMain() throws IOException {
        // Create temporary weather file
        File tempFile = File.createTempFile("weather", ".txt");
        tempFile.deleteOnExit();

        try (BufferedWriter bw = new BufferedWriter(new FileWriter(tempFile))) {
            bw.write("id:IDS60901\n");
            bw.write("name:Adelaide\n");
            bw.write("state:SA\n");
            bw.write("lat:-34.9\n");
            bw.write("lon:138.6\n");
        }

        // Simulate user input for host:port and file path
        String simulatedInput = "localhost:12345\n" + tempFile.getAbsolutePath() + "\n";
        ByteArrayInputStream in = new ByteArrayInputStream(simulatedInput.getBytes());
        System.setIn(in);

        // Run main
        ContentServer.main(new String[]{});

        // Passes if no exception
    }
}
