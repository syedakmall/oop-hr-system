package backend.server;

import backend.exception.HrException;
import backend.util.JsonUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Parent of every API handler. It does the work common to all endpoints:
 *   1. adds CORS headers so the Vite dev server (localhost:5173) may call us
 *   2. answers browser "preflight" OPTIONS requests
 *   3. calls the subclass's route(...) method
 *   4. CATCHES our custom exceptions and turns them into JSON errors
 *        { "error": "EmployeeNotFoundException", "message": "..." }
 *      with the HTTP status that the exception defines.
 */
public abstract class BaseHandler implements HttpHandler {

    /** Implemented by each handler: decide what to do based on method and path. */
    protected abstract ApiResponse route(ApiRequest request) throws HrException;

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, PUT, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");

        if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            exchange.sendResponseHeaders(204, -1); // preflight: no body
            exchange.close();
            return;
        }

        ApiResponse response;
        try {
            ApiRequest request = new ApiRequest(exchange);
            response = route(request);
        } catch (HrException e) {
            // One of OUR exceptions: send its own status code and message
            response = ApiResponse.error(e.getHttpStatus(), e.getClass().getSimpleName(), e.getMessage());
        } catch (Exception e) {
            // Anything unexpected: log it and send a generic 500 instead of crashing
            e.printStackTrace();
            response = ApiResponse.error(500, "InternalServerError", "Something went wrong on the server: " + e);
        }

        System.out.println(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " -> " + response.getStatus());
        send(exchange, response);
    }

    private void send(HttpExchange exchange, ApiResponse response) throws IOException {
        byte[] bytes = response.getJson().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(response.getStatus(), bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    // ---- helpers for subclasses ----------------------------------------------

    protected ApiResponse notFound(ApiRequest req) {
        return ApiResponse.error(404, "NotFound", "No endpoint for " + req.getMethod() + " " + req.getPath() + ".");
    }

    /** Joins already-built JSON objects into a JSON array. */
    protected static String jsonArray(String[] items, int count) {
        return JsonUtil.array(items, count);
    }
}
