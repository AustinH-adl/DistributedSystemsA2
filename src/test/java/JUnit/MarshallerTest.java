package JUnit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import weather.common.Marshaller;
import weather.common.HttpRequest;

import static org.junit.jupiter.api.Assertions.*;

class MarshallerTest {

    private final Marshaller marshaller = new Marshaller();

    @Test
    void testMapToJsonAndParseJson() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("a", "1");
        data.put("b", "2");

        String json = marshaller.mapToJson(data);
        assertNotNull(json);
        JsonElement element = marshaller.parseJson(json);
        assertNotNull(element);
        assertTrue(element.isJsonObject());
        assertEquals("1", element.getAsJsonObject().get("a").getAsString());
    }

    @Test
    void testParseInvalidJsonReturnsNull() {
        assertNull(marshaller.parseJson("INVALID JSON"));
    }

    @Test
    void testBuildPutRequest() {
        String jsonBody = "{\"temp\":25}";
        String request = marshaller.buildPutRequest("localhost", jsonBody, 5);
        assertTrue(request.contains("PUT /weather.json HTTP/1.1"));
        assertTrue(request.contains("Lamport-Clock: 5"));
        assertTrue(request.endsWith(jsonBody));
    }

    @Test
    void testParseHttpResponseWithJsonBody() {
        String response = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n\r\n{\"temp\":30}";
        Map<String, Object> parsed = marshaller.parseHttpResponse(response);
        assertTrue(parsed.containsKey("headers"));
        assertTrue(parsed.containsKey("body"));
        Object body = parsed.get("body");
        assertTrue(body instanceof Map);
        Map<?, ?> bodyMap = (Map<?, ?>) body;
        assertEquals(30.0, bodyMap.get("temp"));
    }

    @Test
    void testExtractLamportFromResponse() {
        String resp = "HTTP/1.1 200 OK\r\nLamport-Clock: 42\r\n\r\n{}";
        int lamport = marshaller.extractLamportFromResponse(resp);
        assertEquals(42, lamport);

        // Missing Lamport
        String resp2 = "HTTP/1.1 200 OK\r\n\r\n{}";
        assertEquals(-1, marshaller.extractLamportFromResponse(resp2));
    }

    @Test
    void testParseHttpRequest() throws Exception {
        String rawRequest = """
                PUT /weather.json HTTP/1.1
                Host: localhost
                Content-Length: 13
                
                {"a":1,"b":2}""";

        ByteArrayInputStream in = new ByteArrayInputStream(rawRequest.getBytes(StandardCharsets.UTF_8));
        HttpRequest req = marshaller.parseHttpRequest(in);

        assertEquals("PUT", req.getMethod());
        assertEquals("/weather.json", req.getPath());
        assertEquals("HTTP/1.1", req.getHttpVersion());
        assertEquals("localhost", req.getHeaders().get("Host"));
        assertEquals("{\"a\":1,\"b\":2}", req.getBody());
    }

    @Test
    void testBuildRawAndJsonResponse() {
        JsonObject body = new JsonObject();
        body.addProperty("temp", 25);
        String resp = marshaller.buildRawResponse(200, "OK", body, 7);
        assertTrue(resp.startsWith("HTTP/1.1 200 OK"));
        assertTrue(resp.contains("Lamport-Clock: 7"));
        assertTrue(resp.contains("\"temp\":25"));

        String jsonResp = marshaller.buildJsonResponse(200, "OK", body, 7);
        assertEquals(resp, jsonResp); // buildJsonResponse just calls buildRawResponse
    }
}