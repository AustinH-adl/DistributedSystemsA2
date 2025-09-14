package JUnit;

import org.junit.jupiter.api.*;
import weather.common.GETClient;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class GETClientTest {

    private static ExecutorService executor;

    @BeforeAll
    static void setupExecutor() {
        executor = Executors.newCachedThreadPool();
    }

    @AfterAll
    static void shutdownExecutor() {
        if (executor != null && !executor.isShutdown()) {
            executor.shutdownNow();
        }
    }

    /**
     * Starts a mock HTTP server on a given port that responds with the given response.
     */
    private void startMockServer(int port, String response, boolean assertLamport) {
        executor.submit(() -> {
            try (ServerSocket server = new ServerSocket(port)) {
                Socket client = server.accept();
                BufferedReader reader = new BufferedReader(new InputStreamReader(client.getInputStream()));
                BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(client.getOutputStream()));

                String line;
                while ((line = reader.readLine()) != null && !line.isEmpty()) {
                    if (assertLamport && line.toLowerCase().startsWith("lamport-clock:")) {
                        int clientLamport = Integer.parseInt(line.split(":")[1].trim());
                        assertEquals(1, clientLamport); // first increment
                    }
                }

                writer.write(response);
                writer.flush();
                client.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
    }

    @Test
    void testFetchWeatherSuccessWithLamportUpdate() throws Exception {
        int port = 6000;
        String jsonBody = "{\"temp\":25}";
        String response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json\r\n" +
                "Lamport-Clock: 5\r\n" +
                "Content-Length: " + jsonBody.getBytes().length + "\r\n\r\n" +
                jsonBody;

        startMockServer(port, response, true);

        GETClient client = new GETClient("localhost", port);

        ByteArrayOutputStream outContent = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        System.setOut(new PrintStream(outContent));

        client.fetchWeather(null); // fetch all

        System.setOut(originalOut);
        String output = outContent.toString();

        assertTrue(output.contains("\"temp\":25") || output.contains("25"), "Output should include temperature");
    }

    @Test
    void testFetchWeatherWithStationId() throws Exception {
        int port = 6001;
        String jsonBody = "{\"id\":\"ST01\",\"temp\":20}";
        String response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json\r\n" +
                "Lamport-Clock: 10\r\n" +
                "Content-Length: " + jsonBody.getBytes().length + "\r\n\r\n" +
                jsonBody;

        startMockServer(port, response, false);

        GETClient client = new GETClient("localhost", port);

        ByteArrayOutputStream outContent = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        System.setOut(new PrintStream(outContent));

        client.fetchWeather("ST01");

        System.setOut(originalOut);
        String output = outContent.toString();

        assertTrue(output.contains("\"id\":\"ST01\"") || output.contains("ST01"));
        assertTrue(output.contains("\"temp\":20") || output.contains("20"));
    }

    @Test
    void testFetchWeatherRetriesOn500() throws Exception {
        int port = 6002;
        String response = "HTTP/1.1 500 Internal Server Error\r\nContent-Length: 0\r\n\r\n";
        startMockServer(port, response, false);

        GETClient client = new GETClient("localhost", port);

        // Capture System.err instead of System.out
        ByteArrayOutputStream errContent = new ByteArrayOutputStream();
        PrintStream originalErr = System.err;
        System.setErr(new PrintStream(errContent));

        client.fetchWeather(null);

        System.setErr(originalErr);
        String output = errContent.toString();

        assertTrue(output.contains("Server error 500") || output.contains("All attempts failed"));
    }

    @Test
    void testFetchWeatherStopsOn400() throws Exception {
        int port = 6003;
        String response = "HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n";
        startMockServer(port, response, false);

        GETClient client = new GETClient("localhost", port);

        // Capture System.err instead of System.out
        ByteArrayOutputStream errContent = new ByteArrayOutputStream();
        PrintStream originalErr = System.err;
        System.setErr(new PrintStream(errContent));

        client.fetchWeather(null);

        System.setErr(originalErr);
        String output = errContent.toString();

        assertTrue(output.contains("Client error 400") || output.contains("Cannot retry"));
    }
}
