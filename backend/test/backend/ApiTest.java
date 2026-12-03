package backend;

import com.sun.net.httpserver.HttpServer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.time.DayOfWeek;
import java.time.LocalDate;

// Starts the backend on a temp data folder and calls every URL the website uses
public class ApiTest {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static String base;
    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        System.setProperty("hr.data", Files.createTempDirectory("hr-test-").toString()); // before Data is used
        System.setProperty("ai.endpoint", "http://127.0.0.1:1"); // no AI here, so AI calls give 503
        HttpServer server = Main.start(0); // port 0: any free port
        base = "http://localhost:" + server.getAddress().getPort() + "/api";

        // ---- security ----
        call("GET", "/session", null, null, 401);
        call("GET", "/nothing-here", null, null, 404);
        String admin = cookie(call("POST", "/login", "{\"username\":\"admin\",\"password\":\"admin123\"}", null, 200));
        call("GET", "/session", null, admin, 200);
        check("POST without the X-HR-Request header is refused", send("POST", "/logout", null, admin, false).statusCode() == 403);

        // ---- HR pages ----
        call("GET", "/dashboard", null, admin, 200);
        call("GET", "/employees", null, admin, 200);
        call("GET", "/employees?includeCounts=true", null, admin, 200);
        call("GET", "/employees/grades?includeStipend=true", null, admin, 200);
        call("GET", "/employees/E999", null, admin, 404);
        String e002 = call("GET", "/employees/E002", null, admin, 200).body();

        String newIntern = "{\"type\":\"INTERN\",\"name\":\"Test Intern\",\"email\":\"test.intern@oop.my\","
                + "\"department\":\"Finance\",\"position\":\"Finance Intern\",\"salary\":1500,"
                + "\"joinDate\":\"" + LocalDate.now().minusMonths(1) + "\",\"extra\":\"Universiti Malaya\"}";
        String id = Json.parse(call("POST", "/employees", newIntern, admin, 201).body()).getString("id");
        call("PUT", "/employees/" + id, "{\"position\":\"Accounting Intern\"}", admin, 200);
        call("POST", "/employees/" + id + "/deactivate", "{}", admin, 200);
        call("POST", "/employees/" + id + "/activate", "{}", admin, 200);

        LocalDate lastQuarter = LocalDate.now().minusMonths(3);
        int quarter = (lastQuarter.getMonthValue() - 1) / 3 + 1;
        call("GET", "/reviews", null, admin, 200);
        call("GET", "/reviews?employeeId=E001", null, admin, 200);
        call("GET", "/reviews/periods", null, admin, 200);
        call("POST", "/reviews/preview", "{\"quality\":4,\"delivery\":4,\"teamwork\":3,\"attendance\":5}", admin, 200);
        call("POST", "/reviews", "{\"employeeId\":\"" + id + "\",\"year\":" + lastQuarter.getYear() + ",\"quarter\":" + quarter
                + ",\"quality\":4,\"delivery\":4,\"teamwork\":4,\"attendance\":4,\"comment\":\"Good start\"}", admin, 201);
        call("POST", "/reviews", "{\"employeeId\":\"" + id + "\",\"year\":2025,\"quarter\":1,\"quality\":9,"
                + "\"delivery\":4,\"teamwork\":4,\"attendance\":4}", admin, 400);

        LocalDate day = LocalDate.now();
        while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) day = day.plusDays(1);
        String leave = "{\"employeeId\":\"" + id + "\",\"type\":\"Annual\",\"startDate\":\"" + day + "\",\"endDate\":\"" + day + "\"";
        call("GET", "/leave", null, admin, 200);
        call("GET", "/leave?employeeId=E001", null, admin, 200);
        call("POST", "/leave/preview", leave + "}", admin, 200);
        call("POST", "/leave", leave + ",\"reason\":\"Test\"}", admin, 201);
        call("POST", "/leave", leave + ",\"reason\":\"Same day again\"}", admin, 400);

        call("GET", "/promotions", null, admin, 200);
        call("GET", "/promotions?employeeId=E002", null, admin, 200);
        String check = call("GET", "/promotions/check/E001", null, admin, 200).body();
        double salary = Json.parse(check).get("suggestedSalary").asDouble();
        call("POST", "/promotions/E001", "{\"newSalary\":" + salary + ",\"note\":\"Test promotion\"}", admin, 201);
        call("POST", "/promotions/E008", "{\"newSalary\":17000}", admin, 422); // already at G5

        call("GET", "/ai/promotion-report/E004", null, admin, 503);
        call("POST", "/ai/compare", "{\"employeeIds\":[\"E004\",\"E005\"]}", admin, 503);
        call("POST", "/ai/ask", "{\"question\":\"Who in Engineering is ready for promotion?\"}", admin, 503);
        call("POST", "/ai/ask", "{\"question\":\"\"}", admin, 400); // empty question

        // ---- an employee account: code, activation, sign-in, portal pages ----
        call("GET", "/accounts/E002/status", null, admin, 200);
        String code = Json.parse(call("POST", "/accounts/E002/code", "{}", admin, 200).body()).getString("code");
        String proof = "\"employeeId\":\"E002\",\"email\":\"" + Json.parse(e002).getString("email") + "\",\"code\":\"" + code + "\"";
        call("POST", "/activation/verify", "{" + proof + "}", null, 200);
        call("POST", "/activation/complete", "{" + proof + ",\"newPassword\":\"pw-one-1\",\"confirmation\":\"pw-one-1\"}", null, 201);

        String employee = cookie(call("POST", "/login", "{\"username\":\"E002\",\"password\":\"pw-one-1\"}", null, 200));
        call("GET", "/dashboard", null, employee, 403); // HR pages are not for employees
        call("GET", "/me/overview", null, employee, 200);
        call("GET", "/me/performance", null, employee, 200);
        call("GET", "/me/development", null, employee, 200);
        call("GET", "/me/coach", null, employee, 503);
        call("POST", "/me/ask", "{\"question\":\"How many leave days do I have?\"}", employee, 503);
        call("POST", "/me/password", "{\"currentPassword\":\"pw-one-1\",\"newPassword\":\"pw-two-2\",\"confirmation\":\"pw-two-2\"}", employee, 200);
        call("GET", "/me/overview", null, employee, 401); // signed out by the password change

        // a new code resets the password
        call("POST", "/accounts/E002/code", "{}", admin, 200);
        call("POST", "/login", "{\"username\":\"E002\",\"password\":\"pw-two-2\"}", null, 401);

        call("POST", "/admin/password", "{\"currentPassword\":\"admin123\",\"newPassword\":\"new-admin-1\",\"confirmation\":\"new-admin-1\"}", admin, 200);
        admin = cookie(call("POST", "/login", "{\"username\":\"admin\",\"password\":\"new-admin-1\"}", null, 200));
        call("POST", "/logout", "{}", admin, 200);

        server.stop(0);
        System.out.println(failures == 0 ? "All checks passed." : failures + " check(s) failed.");
        System.exit(failures == 0 ? 0 : 1);
    }

    // Sends a request and checks the status code
    private static HttpResponse<String> call(String method, String path, String body, String cookie, int expected)
            throws Exception {
        HttpResponse<String> response = send(method, path, body, cookie, true);
        check(method + " " + path + " -> " + expected + " (got " + response.statusCode() + ")", response.statusCode() == expected);
        return response;
    }

    private static HttpResponse<String> send(String method, String path, String body, String cookie, boolean header)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (header) b.header("X-HR-Request", "1");
        if (cookie != null) b.header("Cookie", cookie);
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    // "hr_session=abc" from the Set-Cookie header of a sign-in.
    private static String cookie(HttpResponse<String> response) {
        return response.headers().firstValue("Set-Cookie").orElse("").split(";")[0];
    }

    private static void check(String what, boolean ok) {
        if (!ok) failures++;
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
    }
}
