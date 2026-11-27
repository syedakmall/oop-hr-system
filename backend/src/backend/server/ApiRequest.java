package backend.server;

import backend.exception.InvalidInputException;
import backend.util.JsonParser;
import backend.util.JsonValue;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * A simpler view of an incoming HTTP request:
 *   - method        GET / POST / PUT
 *   - path segments "/api/employees/E001/deactivate" -> ["employees", "E001", "deactivate"]
 *   - query values  "?employeeId=E001"
 *   - JSON body     parsed with our own JsonParser
 */
public class ApiRequest {

    private final String method;
    private final String path;
    private final String[] segments;
    private final String query;
    private final String rawBody;
    private JsonValue body; // parsed on first use

    public ApiRequest(HttpExchange exchange) throws IOException {
        this.method = exchange.getRequestMethod().toUpperCase();
        this.query = exchange.getRequestURI().getRawQuery();
        this.path = exchange.getRequestURI().getPath();

        // Split the path and drop the empty first part and the "api" prefix
        String[] parts = exchange.getRequestURI().getPath().split("/");
        int start = 0;
        while (start < parts.length && (parts[start].isEmpty() || parts[start].equals("api"))) {
            start++;
        }
        int count = 0;
        for (int i = start; i < parts.length; i++) {
            if (!parts[i].isEmpty()) count++;
        }
        segments = new String[count];
        int n = 0;
        for (int i = start; i < parts.length; i++) {
            if (!parts[i].isEmpty()) segments[n++] = URLDecoder.decode(parts[i], StandardCharsets.UTF_8);
        }

        try (InputStream in = exchange.getRequestBody()) {
            this.rawBody = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public String getMethod() { return method; }

    public String getPath() { return path; }

    /** Number of path parts after /api, e.g. /api/employees/E001 -> 2 */
    public int segmentCount() { return segments.length; }

    /** Path part i (0 = resource name), or null if there is none. */
    public String segment(int i) {
        return i < segments.length ? segments[i] : null;
    }

    /** Value of a query parameter (?name=value), or null. */
    public String queryParam(String name) {
        if (query == null) return null;
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv[0].equals(name)) {
                return kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8).trim() : "";
            }
        }
        return null;
    }

    /** The parsed JSON body (throws InvalidInputException if it isn't valid JSON). */
    public JsonValue body() throws InvalidInputException {
        if (body == null) {
            body = JsonParser.parse(rawBody);
            if (!body.isObject()) {
                throw new InvalidInputException("Request body must be a JSON object.");
            }
        }
        return body;
    }

    /** A text field from the body, or null if it is missing. */
    public String str(String field) throws InvalidInputException {
        return body().getString(field);
    }

    /** A number field from the body, or NaN if missing. Throws if present but not a number. */
    public double num(String field) throws InvalidInputException {
        JsonValue v = body().get(field);
        if (v == null || v.isNull() || (v.asString() != null && v.asString().trim().isEmpty())) {
            return Double.NaN;
        }
        double d = v.asDouble();
        if (Double.isNaN(d)) {
            throw new InvalidInputException("'" + field + "' must be a number.");
        }
        return d;
    }

    /** A whole-number field that must be present. */
    public int requiredInt(String field) throws InvalidInputException {
        double d = num(field);
        if (Double.isNaN(d)) {
            throw new InvalidInputException("'" + field + "' is required.");
        }
        return (int) d;
    }
}
