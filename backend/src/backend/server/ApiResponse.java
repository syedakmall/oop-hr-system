package backend.server;

import backend.util.JsonUtil;

/**
 * What a handler sends back: an HTTP status code and a JSON body.
 */
public class ApiResponse {

    private final int status;
    private final String json;

    private ApiResponse(int status, String json) {
        this.status = status;
        this.json = json;
    }

    public static ApiResponse ok(String json) {
        return new ApiResponse(200, json);
    }

    public static ApiResponse created(String json) {
        return new ApiResponse(201, json);
    }

    /** For routing problems that are not business errors (unknown URL, wrong method). */
    public static ApiResponse error(int status, String errorName, String message) {
        return new ApiResponse(status, JsonUtil.error(errorName, message));
    }

    public int getStatus() { return status; }
    public String getJson() { return json; }
}
