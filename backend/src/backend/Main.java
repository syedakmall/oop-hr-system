package backend;

import backend.HrException.AccessDeniedException;
import backend.HrException.InvalidInputException;
import backend.HrException.InvalidReviewScoreException;
import backend.HrException.StorageException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

// Starts the server on port 8080. Every URL is listed in route().
// Requests run one at a time; only AI calls run outside the lock.
public class Main {
    public static final int PORT = 8080;

    public static void main(String[] args) {
        System.out.println("=== HR Manager backend ===");
        System.out.println("Data folder: " + Data.DIR.toAbsolutePath());
        try {
            start(PORT);
            System.out.println("AI model: " + AIHelper.model());
            System.out.println("Server running at http://localhost:" + PORT + "/api   (Ctrl+C to stop)");
        } catch (BindException e) {
            System.err.println("Port " + PORT + " is already in use. Is the backend already running?");
        } catch (IOException e) {
            System.err.println("Could not start the backend: " + e.getMessage());
        }
    }

    // Loads the data and starts the server (the test calls this too).
    static HttpServer start(int port) throws IOException {
        synchronized (Data.class) {
            boolean fresh = Data.load();
            Accounts.load(fresh);
            System.out.println("Loaded " + Data.employeeCount + " employees, " + Data.reviewCount + " reviews, "
                    + Data.leaveCount + " leave records, " + Data.promotionCount + " promotions, "
                    + Data.gradeCount + " grades.");
        }
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", Main::handle);
        // one thread per request, so slow AI calls don't block others
        server.setExecutor(task -> new Thread(task).start());
        server.start();
        return server;
    }

    // ---- one request ----

    // Reply: status, JSON body and maybe a cookie
    record Reply(int status, String json, String cookie) {
        static Reply ok(String json) { return new Reply(200, json, null); }
        static Reply created(String json) { return new Reply(201, json, null); }
        Reply withCookie(String token) {
            String c = "hr_session=" + token + "; Path=/api; HttpOnly; SameSite=Strict";
            if (token.isEmpty()) c += "; Max-Age=0"; // an empty token signs the browser out
            if (Boolean.getBoolean("hr.secureCookies")) c += "; Secure";
            return new Reply(status, json, c);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        Reply reply;
        Request r = null;
        try {
            r = new Request(exchange);
            reply = r.isAi() ? answerAi(r) : answer(r);
        } catch (HrException e) {
            // one of our own exceptions: its own status code and message
            reply = new Reply(e.status, Json.error(e.getClass().getSimpleName(), e.getMessage()), null);
            if (e instanceof StorageException) reloadAfterFailedSave();
        } catch (Exception e) {
            // anything unexpected: log it and answer 500 instead of crashing
            e.printStackTrace();
            reply = new Reply(500, Json.error("InternalServerError", "Something went wrong on the server: " + e), null);
        }
        System.out.println(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " -> " + reply.status());

        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        if (reply.cookie() != null) exchange.getResponseHeaders().set("Set-Cookie", reply.cookie());
        byte[] bytes = reply.json().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(reply.status(), bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    // A save failed: reload the files
    private static void reloadAfterFailedSave() {
        synchronized (Data.class) {
            try {
                Data.load();
                Accounts.load(false);
            } catch (IOException | RuntimeException e) {
                System.err.println("Could not reload the data files: " + e.getMessage());
            }
        }
    }

    // Normal requests run while holding the data lock
    private static Reply answer(Request r) throws HrException {
        synchronized (Data.class) {
            checkAccess(r);
            return route(r);
        }
    }

    // AI requests check access under the lock, then answer outside it
    private static Reply answerAi(Request r) throws HrException {
        synchronized (Data.class) {
            checkAccess(r);
        }
        String json;
        if (r.is("GET", "ai", "promotion-report", "*")) {
            json = Ai.promotionReport(r.part(2));
        } else if (r.is("POST", "ai", "compare")) {
            json = Ai.compare(r.body().get("employeeIds"));
        } else if (r.is("POST", "ai", "ask")) {
            json = AiChat.askHr(r.str("question"));
        } else if (r.is("GET", "me", "coach")) {
            json = AiChat.coach(r.who.user());
        } else if (r.is("POST", "me", "ask")) {
            json = AiChat.myRecord(r.who.user(), r.str("question"));
        } else {
            return notFound(r);
        }
        return Reply.ok(json);
    }

    // Who may call what: me = employees, everything else = HR
    private static void checkAccess(Request r) throws HrException {
        String first = r.part(0) == null ? "" : r.part(0);
        String needed = switch (first) {
            case "employees", "reviews", "leave", "promotions", "ai", "dashboard", "accounts", "admin" -> Accounts.ADMIN;
            case "me" -> Accounts.EMPLOYEE;
            case "session", "logout" -> "SIGNED_IN";
            default -> "PUBLIC";
        };
        if (!needed.equals("PUBLIC")) {
            r.who = Accounts.requireSession(r.token);
            if (!needed.equals("SIGNED_IN") && !needed.equals(r.who.role())) throw new AccessDeniedException();
        }
        // this header blocks cross-site form posts
        if (!r.method.equals("GET") && !"1".equals(r.header("X-HR-Request"))) throw new AccessDeniedException();
    }

    // ---- every URL ----

    private static Reply route(Request r) throws HrException {
        // ---- signing in and out ----
        if (r.is("POST", "login")) {
            Accounts.Who who = Accounts.login(r.str("username"), r.str("password"));
            return identity(who).withCookie(Accounts.startSession(who, r.token));
        }
        if (r.is("GET", "session")) return identity(r.who);
        if (r.is("POST", "logout")) {
            Accounts.endSession(r.token);
            return Reply.ok("{}").withCookie("");
        }

        // ---- accounts: activation codes, activation, password changes ----
        if (r.is("GET", "accounts", "*", "status")) return Reply.ok(Json.obj("status", Accounts.status(r.part(1))));
        if (r.is("POST", "accounts", "*", "code")) return Reply.ok(Accounts.issueCode(r.part(1)));
        if (r.is("POST", "activation", "verify") || r.is("POST", "activation", "complete")) {
            boolean finish = r.part(1).equals("complete");
            Accounts.activate(r.secret("employeeId"), r.secret("email"), r.secret("code"),
                    r.secret("newPassword"), r.secret("confirmation"), finish);
            return finish ? Reply.created("{}") : Reply.ok("{}");
        }
        if (r.is("POST", "me", "password") || r.is("POST", "admin", "password")) {
            Accounts.changePassword(r.who, r.secret("currentPassword"), r.secret("newPassword"), r.secret("confirmation"));
            return Reply.ok("{}").withCookie(""); // every session ended: sign in again with the new password
        }

        // ---- employees ----
        if (r.is("GET", "employees")) return Reply.ok(Hr.employeesJson("true".equals(r.query("includeCounts"))));
        if (r.is("POST", "employees")) {
            Employee e = Hr.createEmployee(r.str("id"), r.str("type"), r.str("name"), r.str("email"),
                    r.str("department"), r.str("position"), r.integer("grade", 0), r.num("salary"),
                    r.str("joinDate"), r.str("extra"));
            return Reply.created(Hr.employeeJson(e));
        }
        if (r.is("GET", "employees", "grades")) return Reply.ok(Hr.gradesJson("true".equals(r.query("includeStipend"))));
        if (r.is("GET", "employees", "*")) return Reply.ok(Hr.employeeJson(Data.getEmployee(r.part(1))));
        if (r.is("PUT", "employees", "*")) {
            Employee e = Hr.updateEmployee(r.part(1), r.str("name"), r.str("email"), r.str("department"),
                    r.str("position"), r.num("salary"), r.str("extra"));
            return Reply.ok(Hr.employeeJson(e));
        }
        if (r.is("POST", "employees", "*", "deactivate")) {
            Employee e = Hr.setActive(r.part(1), false);
            Accounts.endSessions(Accounts.EMPLOYEE, e.getId());
            return Reply.ok(Hr.employeeJson(e));
        }
        if (r.is("POST", "employees", "*", "activate")) return Reply.ok(Hr.employeeJson(Hr.setActive(r.part(1), true)));

        // ---- reviews ----
        if (r.is("GET", "reviews")) return Reply.ok(Hr.reviewsJson(r.query("employeeId")));
        if (r.is("GET", "reviews", "periods")) return Reply.ok(Hr.reviewPeriodsJson());
        if (r.is("POST", "reviews")) {
            Review review = Hr.addReview(r.str("employeeId"), r.integer("year", null), r.integer("quarter", null),
                    r.score("quality"), r.score("delivery"), r.score("teamwork"), r.score("attendance"), r.str("comment"));
            return Reply.created(review.toJson());
        }
        if (r.is("POST", "reviews", "preview")) {
            return Reply.ok(Hr.reviewPreview(r.score("quality"), r.score("delivery"), r.score("teamwork"), r.score("attendance")));
        }

        // ---- leave ----
        if (r.is("GET", "leave")) return Reply.ok(Hr.leaveJson(r.query("employeeId")));
        if (r.is("POST", "leave")) {
            Leave l = Hr.addLeave(r.str("employeeId"), r.str("type"), r.str("startDate"), r.str("endDate"), r.str("reason"));
            return Reply.created(l.toJson());
        }
        if (r.is("POST", "leave", "preview")) {
            return Reply.ok(Hr.leavePreview(r.str("employeeId"), r.str("type"), r.str("startDate"), r.str("endDate")));
        }

        // ---- promotions ----
        if (r.is("GET", "promotions")) return Reply.ok(Promotions.historyJson(r.query("employeeId")));
        if (r.is("GET", "promotions", "check", "*")) return Reply.ok(Promotions.check(r.part(2)).toJson());
        if (r.is("POST", "promotions", "*")) {
            Promotion p = Promotions.promote(r.part(1), r.num("newSalary"), r.str("note"));
            return Reply.created(Json.obj("promotion", Json.raw(p.toJson()),
                    "employee", Json.raw(Data.getEmployee(r.part(1)).toJson())));
        }

        // ---- dashboard and the employee portal ----
        if (r.is("GET", "dashboard")) return Reply.ok(Reports.dashboardJson());
        if (r.is("GET", "me", "overview")) return Reply.ok(Reports.overviewJson(r.who.user()));
        if (r.is("GET", "me", "performance")) return Reply.ok(Reports.performanceJson(r.who.user()));
        if (r.is("GET", "me", "development")) return Reply.ok(Reports.developmentJson(r.who.user()));

        return notFound(r);
    }

    private static Reply identity(Accounts.Who who) {
        return Reply.ok(Json.obj("success", true, "username", who.user(), "role", who.role()));
    }

    private static Reply notFound(Request r) {
        return new Reply(404, Json.error("NotFound", "No endpoint for " + r.method + " " + r.path + "."), null);
    }

    // ---- reading a request ----

    // One request: method, path parts, query, body and session
    static class Request {
        final String method;
        final String path;
        final String[] parts;   // "/api/employees/E001/deactivate" -> ["employees", "E001", "deactivate"]
        final String query;
        final String rawBody;
        final String token;     // the hr_session cookie, or null
        final HttpExchange exchange;
        Accounts.Who who;       // set once the session is checked
        private Json.Value body;

        Request(HttpExchange exchange) throws IOException {
            this.exchange = exchange;
            method = exchange.getRequestMethod().toUpperCase();
            path = exchange.getRequestURI().getPath();
            query = exchange.getRequestURI().getRawQuery();
            String[] pieces = path.split("/");
            String[] kept = new String[pieces.length];
            int n = 0;
            for (String piece : pieces) {
                if (piece.isEmpty() || (n == 0 && piece.equals("api"))) continue;
                kept[n++] = URLDecoder.decode(piece, StandardCharsets.UTF_8);
            }
            parts = new String[n];
            for (int i = 0; i < n; i++) parts[i] = kept[i];
            try (InputStream in = exchange.getRequestBody()) {
                rawBody = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            token = cookie("hr_session");
        }

        // True if method and path match ("*" matches any part)
        boolean is(String m, String... pattern) {
            if (!method.equals(m) || parts.length != pattern.length) return false;
            for (int i = 0; i < pattern.length; i++) {
                if (!pattern[i].equals("*") && !pattern[i].equals(parts[i])) return false;
            }
            return true;
        }

        boolean isAi() {
            return "ai".equals(part(0)) || is("GET", "me", "coach") || is("POST", "me", "ask");
        }

        String part(int i) {
            return i < parts.length ? parts[i] : null;
        }

        String header(String name) {
            return exchange.getRequestHeaders().getFirst(name);
        }

        private String cookie(String name) {
            String cookies = header("Cookie");
            if (cookies == null) return null;
            for (String piece : cookies.split(";")) {
                if (piece.trim().startsWith(name + "=")) return piece.trim().substring(name.length() + 1);
            }
            return null;
        }

        // A query value (?name=value), trimmed, or null.
        String query(String name) {
            if (query == null) return null;
            for (String pair : query.split("&")) {
                String[] kv = pair.split("=", 2);
                if (kv[0].equals(name)) return kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8).trim() : "";
            }
            return null;
        }

        // The JSON body, which must be an object.
        Json.Value body() throws InvalidInputException {
            if (body == null) {
                Json.Value parsed = Json.parse(rawBody);
                if (!parsed.isObject()) throw new InvalidInputException("Request body must be a JSON object.");
                body = parsed;
            }
            return body;
        }

        // A text field (numbers become text), or null if missing.
        String str(String field) throws InvalidInputException {
            return body().getString(field);
        }

        // A number field, or NaN if missing
        double num(String field) throws InvalidInputException {
            Json.Value v = body().get(field);
            if (v == null || v.isNull()) return Double.NaN;
            double d = v.asDouble();
            if (!Double.isFinite(d)) throw new InvalidInputException("'" + field + "' must be a number.");
            return d;
        }

        // A whole number, or missingValue when missing
        int integer(String field, Integer missingValue) throws InvalidInputException {
            Json.Value v = body().get(field);
            String text = v == null ? null : v.text;
            if (v == null || v.isNull() || (text != null && text.isBlank())) {
                if (missingValue != null) return missingValue;
                throw new InvalidInputException("'" + field + "' is required.");
            }
            try {
                if (text != null) return new BigDecimal(text.trim()).intValueExact();
            } catch (ArithmeticException | NumberFormatException notWhole) {
                // fractions, bad text and huge numbers all get the message below
            }
            throw new InvalidInputException("'" + field + "' must be a whole number in the Java integer range.");
        }

        // A review score: a whole number, or the website shows "Invalid ... score".
        double score(String field) throws InvalidReviewScoreException {
            try {
                return integer(field, null);
            } catch (InvalidInputException invalid) {
                throw new InvalidReviewScoreException("Invalid " + field + " score. Enter a whole number from 1 to 5.");
            }
        }

        // A text field for account requests: only real JSON strings count.
        String secret(String field) throws InvalidInputException {
            Json.Value v;
            try {
                v = body().get(field);
            } catch (InvalidInputException malformed) {
                throw new InvalidInputException("Expected a JSON object for this account request.");
            }
            return v != null && v.isString() ? v.text : null;
        }
    }
}
