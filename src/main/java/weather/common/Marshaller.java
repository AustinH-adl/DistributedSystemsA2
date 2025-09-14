package weather.common;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Marshaller provides helper methods for serializing/deserializing JSON data
 * and building/parsing HTTP requests and responses.
 * <p>
 * Used both by client (GETClient, ContentServer) and server (AggregationServer) components.
 */
public class Marshaller {
    private final Gson gson = new Gson();

    /* ================================
       Common JSON helpers
    =================================*/

    /**
     * Converts a Map of key/value pairs into a JSON string.
     *
     * @param data the map of data to convert
     * @return JSON string representation
     */
    public String mapToJson(Map<String, String> data) {
        return gson.toJson(data);
    }

    /**
     * Parses a JSON string into a JsonElement.
     *
     * @param json the JSON string
     * @return JsonElement object, or null if parsing fails
     */
    public JsonElement parseJson(String json) {
        try {
            return JsonParser.parseString(json);
        } catch (Exception e) {
            return null;
        }
    }

    /* ================================
       Client-side helpers
    =================================*/

    /**
     * Builds a HTTP PUT request string with JSON body and Lamport clock header.
     *
     * @param host         the server host
     * @param jsonBody     the JSON body to send
     * @param lamportClock the current Lamport clock value
     * @return the complete HTTP PUT request as a string
     */
    public String buildPutRequest(String host, String jsonBody, int lamportClock) {
        StringBuilder builder = new StringBuilder();
        builder.append("PUT /weather.json HTTP/1.1\r\n");
        builder.append("Host: ").append(host).append("\r\n");
        builder.append("User-Agent: ATOMClient/1/0\r\n");
        builder.append("Content-Type: application/json\r\n");
        builder.append("Lamport-Clock: ").append(lamportClock).append("\r\n");
        builder.append("Content-Length: ").append(jsonBody.getBytes(StandardCharsets.UTF_8).length).append("\r\n");
        builder.append("\r\n");
        builder.append(jsonBody);
        return builder.toString();
    }

    /**
     * Parses an HTTP response string into headers and body map.
     *
     * @param response raw HTTP response
     * @return map with keys "headers" (String) and "body" (Map or String)
     */
    public Map<String, Object> parseHttpResponse(String response) {
        Map<String, Object> result = new LinkedHashMap<>();
        String[] parts = response.split("\r\n\r\n", 2);
        String headers = parts[0];
        String body = parts.length > 1 ? parts[1].trim() : "";

        result.put("headers", headers);

        if (!body.isEmpty() && body.startsWith("{")) {
            Type mapType = new TypeToken<Map<String, Object>>() {}.getType();
            Map<String, Object> bodyMap = gson.fromJson(body, mapType);
            result.put("body", bodyMap);
        } else {
            result.put("body", body);
        }

        return result;
    }

    /**
     * Extracts the Lamport clock value from an HTTP response.
     *
     * @param httpResponse raw HTTP response
     * @return Lamport clock value, or -1 if missing
     */
    public int extractLamportFromResponse(String httpResponse) {
        for (String line : httpResponse.split("\r\n")) {
            if (line.toLowerCase().startsWith("lamport-clock:")) {
                return Integer.parseInt(line.split(":")[1].trim());
            }
        }
        return -1; // missing
    }

    /* ================================
       Server-side helpers
    =================================*/

    /**
     * Parses an incoming HTTP request from an InputStream.
     *
     * @param in InputStream of client socket
     * @return HttpRequest object representing method, path, headers, and body
     * @throws IOException if request is empty or malformed
     */
    public HttpRequest parseHttpRequest(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));

        // Request line
        String requestLine = reader.readLine();
        if (requestLine == null || requestLine.isEmpty()) throw new IOException("Empty request");
        String[] parts = requestLine.split(" ", 3);
        if (parts.length < 3) throw new IOException("Malformed request line");

        String method = parts[0];
        String path = parts[1];
        String httpVer = parts[2];

        // Headers
        Map<String, String> headers = new LinkedHashMap<>();
        String line;
        while ((line = reader.readLine()) != null && !line.isEmpty()) {
            int idx = line.indexOf(':');
            if (idx > 0) {
                headers.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
            }
        }

        // Body
        String body = "";
        String cl = headers.getOrDefault("Content-Length", headers.get("content-length"));
        if (cl != null) {
            int length = Integer.parseInt(cl);
            char[] buf = new char[length];
            int read = 0;
            while (read < length) {
                int n = reader.read(buf, read, length - read);
                if (n == -1) break;
                read += n;
            }
            body = new String(buf, 0, read);
        }

        return new HttpRequest(method, path, httpVer, headers, body);
    }

    /**
     * Builds a raw HTTP response string with optional JSON body and Lamport clock.
     *
     * @param statusCode   HTTP status code
     * @param reason       reason phrase
     * @param body         optional JSON body
     * @param lamportClock current Lamport clock
     * @return HTTP response string
     */
    public String buildRawResponse(int statusCode, String reason, JsonObject body, int lamportClock) {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(statusCode).append(" ").append(reason).append("\r\n");
        sb.append("Content-Type: application/json\r\n");
        sb.append("Lamport-Clock: ").append(lamportClock).append("\r\n");

        String bodyStr = "";
        if (body != null) {
            bodyStr = gson.toJson(body);
            sb.append("Content-Length: ").append(bodyStr.getBytes(StandardCharsets.UTF_8).length).append("\r\n");
        } else {
            sb.append("Content-Length: 0\r\n");
        }
        sb.append("\r\n");
        if (!bodyStr.isEmpty()) sb.append(bodyStr);

        return sb.toString();
    }

    /**
     * Prints a formatted representation of the HTTP response body.
     *
     * @param responseMap parsed response map from parseHttpResponse
     */
    public void printFormatted(Map<String, Object> responseMap) {
        if (responseMap == null || responseMap.isEmpty()) return;

        Object bodyObj = responseMap.get("body");

        if (bodyObj instanceof Map<?, ?> bodyMap) {
            boolean isNested = false;

            for (Object value : bodyMap.values()) {
                if (value instanceof Map<?, ?>) {
                    isNested = true;
                    break;
                }
            }

            if (isNested) {
                for (Map.Entry<?, ?> entry : bodyMap.entrySet()) {
                    Object inner = entry.getValue();
                    System.out.println(entry.getKey() + ":");

                    if (inner instanceof Map<?, ?> innerMap) {
                        for (Map.Entry<?, ?> field : innerMap.entrySet()) {
                            System.out.println(field.getKey() + ":" + field.getValue());
                        }
                    } else {
                        System.out.println(inner);
                    }
                    System.out.println();
                }
            } else {
                for (Map.Entry<?, ?> entry : bodyMap.entrySet()) {
                    System.out.println(entry.getKey() + ":" + entry.getValue());
                }
            }
        } else if (bodyObj instanceof String bodyStr && !bodyStr.isEmpty()) {
            System.out.println(bodyStr);
        } else {
            System.out.println("[INFO] Empty response body.");
        }
    }

    /**
     * Builds a JSON HTTP response.
     * Currently an alias for buildRawResponse.
     *
     * @param statusCode   HTTP status code
     * @param reason       reason phrase
     * @param body         optional JSON body
     * @param lamportClock current Lamport clock
     * @return HTTP response string
     */
    public String buildJsonResponse(int statusCode, String reason, JsonObject body, int lamportClock) {
        return buildRawResponse(statusCode, reason, body, lamportClock);
    }
}
