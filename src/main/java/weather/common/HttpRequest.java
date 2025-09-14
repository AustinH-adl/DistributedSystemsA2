package weather.common;

import java.util.HashMap;
import java.util.Map;

/**
 * Represents an HTTP request, including method, path, headers, body, and convenience methods.
 * <p>
 * Supports parsing of the Lamport clock header and query parameters from the path.
 */
public class HttpRequest {
    private final String method;
    private final String path;
    private final String httpVersion;
    private final Map<String, String> headers;
    private final String body;

    /**
     * Constructs an HttpRequest instance.
     *
     * @param method      HTTP method (e.g., GET, PUT)
     * @param path        Request path, including optional query string
     * @param httpVersion HTTP version (e.g., HTTP/1.1)
     * @param headers     Map of HTTP headers; may be null
     * @param body        Request body as a string; may be null
     */
    public HttpRequest(String method, String path, String httpVersion,
                       Map<String, String> headers, String body) {
        this.method = method;
        this.path = path;
        this.httpVersion = httpVersion;
        this.headers = headers != null ? headers : new HashMap<>();
        this.body = body;
    }

    /** Returns the HTTP method (e.g., GET, PUT). */
    public String getMethod() { return method; }

    /** Returns the request path, including optional query string. */
    public String getPath() { return path; }

    /** Returns the HTTP version (e.g., HTTP/1.1). */
    public String getHttpVersion() { return httpVersion; }

    /** Returns the headers map. Never null. */
    public Map<String, String> getHeaders() { return headers; }

    /** Returns the request body. May be null. */
    public String getBody() { return body; }

    /**
     * Retrieves the Lamport clock from headers.
     * <p>
     * Looks for "Lamport-Clock" (case-insensitive). Returns null if missing or invalid.
     *
     * @return the Lamport clock value as Integer, or null if not present or unparsable
     */
    public Integer getLamportClock() {
        String val = headers.getOrDefault("Lamport-Clock", headers.get("lamport-clock"));
        if (val == null) return null;
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Parses query parameters from the path.
     * <p>
     * Simple implementation: splits on '?' and then on '&' and '='.
     * Only supports key=value pairs; keys without values are ignored.
     *
     * @return Map of query parameter names to values; empty if none
     */
    public Map<String, String> getQueryParams() {
        Map<String, String> out = new HashMap<>();
        if (path == null) return out;
        int idx = path.indexOf('?');
        if (idx < 0) return out;
        String q = path.substring(idx + 1);
        String[] pairs = q.split("&");
        for (String p : pairs) {
            String[] kv = p.split("=", 2);
            if (kv.length == 2) out.put(kv[0], kv[1]);
        }
        return out;
    }
}
