package backend.service;

import backend.exception.EmployeeNotFoundException;
import backend.exception.InvalidInputException;
import backend.model.Employee;
import backend.model.PromotionAssessment;
import backend.model.ReadinessResult;
import backend.model.Review;
import backend.model.RuleCheck;
import backend.util.JsonParser;
import backend.util.JsonUtil;
import backend.util.JsonValue;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * AI promotion assistant using Groq's OpenAI-compatible chat API (GPT-OSS model).
 *
 * IMPORTANT DESIGN POINTS (for the report):
 *  1. The AI only RECOMMENDS. The HR Manager makes the final decision by
 *     pressing "Promote" – the AI can never change any data.
 *  2. PRIVACY & FAIRNESS: only ANONYMISED performance data is sent – employment
 *     type, grade, tenure, review scores, trend, leave usage and the rule-based
 *     readiness score. We NEVER send name, gender, age, race, email, employee ID
 *     or anything else that identifies a person or could introduce bias.
 *     In comparisons, candidates are labelled "Candidate A/B/C" and only mapped
 *     back to real employees on our side, after the AI has answered.
 *  3. The app must never crash because of AI: if there is no API key, or the
 *     call fails / times out (15 s), or the answer can't be used, we return the
 *     deterministic rule-based assessment instead.
 */
public class AIService {

    /**
     * Default model. Override it with GROQ_MODEL in config.txt (or the environment),
     * e.g. GROQ_MODEL=openai/gpt-oss-20b for a faster, cheaper model.
     */
    public static final String DEFAULT_MODEL = "openai/gpt-oss-120b";
    public static final String ENDPOINT = "https://api.groq.com/openai/v1/chat/completions";
    public static final int TIMEOUT_SECONDS = 15;
    /** How many times to ask Groq before falling back to the rule-based assessment. */
    public static final int MAX_ATTEMPTS = 3;
    public static final String FALLBACK_MESSAGE = "AI unavailable – showing rule-based assessment";

    /** JSON schema the promotion report must follow (sent to Groq in strict mode). */
    private static final String REPORT_SCHEMA = "{\"name\":\"promotion_report\",\"strict\":true,\"schema\":{"
            + "\"type\":\"object\",\"additionalProperties\":false,"
            + "\"required\":[\"recommendation\",\"strengths\",\"developmentAreas\",\"justification\"],"
            + "\"properties\":{"
            + "\"recommendation\":{\"type\":\"string\",\"enum\":[\"Ready\",\"Almost Ready\",\"Not Yet\"]},"
            + "\"strengths\":{\"type\":\"array\",\"items\":{\"type\":\"string\"}},"
            + "\"developmentAreas\":{\"type\":\"array\",\"items\":{\"type\":\"string\"}},"
            + "\"justification\":{\"type\":\"string\"}}}}";

    /** JSON schema the candidate comparison must follow. */
    private static final String COMPARE_SCHEMA = "{\"name\":\"candidate_ranking\",\"strict\":true,\"schema\":{"
            + "\"type\":\"object\",\"additionalProperties\":false,"
            + "\"required\":[\"ranking\",\"summary\"],"
            + "\"properties\":{"
            + "\"ranking\":{\"type\":\"array\",\"items\":{"
            + "\"type\":\"object\",\"additionalProperties\":false,"
            + "\"required\":[\"candidate\",\"rank\",\"reasoning\"],"
            + "\"properties\":{"
            + "\"candidate\":{\"type\":\"string\",\"enum\":[\"A\",\"B\",\"C\"]},"
            + "\"rank\":{\"type\":\"integer\"},"
            + "\"reasoning\":{\"type\":\"string\"}}}},"
            + "\"summary\":{\"type\":\"string\"}}}}";

    private static final String[] KPI_NAMES = { "Quality of work", "Delivery", "Teamwork", "Attendance" };

    private final PromotionService promotionService;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
            .build();

    public AIService(PromotionService promotionService) {
        this.promotionService = promotionService;
    }

    // =======================================================================
    // 1) Promotion readiness report for one employee
    // =======================================================================

    public String promotionReport(String employeeId) throws EmployeeNotFoundException {
        PromotionAssessment a = promotionService.check(employeeId);
        String profile = buildAnonymisedProfile(a, "Employee");

        String system = "You are an HR analytics assistant that helps a human HR manager assess promotion "
                + "readiness. You only see anonymised performance data. Base your view only on that data. "
                + "Your output is a recommendation; the manager makes the final decision. "
                + "Reply in the required JSON format: recommendation (Ready, Almost Ready or Not Yet), "
                + "exactly 3 strengths and 3 development areas (each under 20 words), "
                + "and a 2-3 sentence justification.";
        String user = "Assess this employee's promotion readiness.\n\n" + profile;

        String header = JsonUtil.pair("employeeId", a.getEmployee().getId()) + ","
                + JsonUtil.pair("employeeName", a.getEmployee().getName()) + ","   // for the UI only – never sent to AI
                + JsonUtil.pair("model", getModel()) + ","
                + JsonUtil.pair("eligible", a.isEligible()) + ","
                + JsonUtil.pairRaw("readiness", a.getReadiness().toJson()) + ","
                + JsonUtil.pair("anonymisedProfile", profile) + ",";

        String apiKey = readApiKey();
        if (apiKey == null) {
            return "{" + header + ruleBasedReportFields(a, "No GROQ_API_KEY configured") + "}";
        }
        try {
            String content = callGroq(apiKey, system, user, REPORT_SCHEMA);
            JsonValue answer = tryParseObject(content);
            if (!isCompleteReport(answer)) {
                // The model answered, but not in our JSON shape: show the raw text
                return "{" + header + JsonUtil.pair("source", "ai-raw") + ","
                        + JsonUtil.pair("message", "AI replied in an unexpected format, so the raw text is shown") + ","
                        + JsonUtil.pair("rawText", content) + "}";
            }
            return "{" + header
                    + JsonUtil.pair("source", "ai") + ","
                    + JsonUtil.pair("message", "AI recommendation. The final decision is yours.") + ","
                    + JsonUtil.pair("recommendation", normaliseRecommendation(answer.getString("recommendation"))) + ","
                    + JsonUtil.pairRaw("strengths", stringList(answer.get("strengths"))) + ","
                    + JsonUtil.pairRaw("developmentAreas", stringList(answer.get("developmentAreas"))) + ","
                    + JsonUtil.pair("justification", textOrEmpty(answer.getString("justification")))
                    + "}";
        } catch (Exception e) {
            System.err.println("AI report failed: " + e);
            return "{" + header + ruleBasedReportFields(a, shortError(e)) + "}";
        }
    }

    // =======================================================================
    // 2) Compare 2–3 candidates for one promotion slot
    // =======================================================================

    public String compare(String[] employeeIds) throws EmployeeNotFoundException, InvalidInputException {
        if (employeeIds.length < 2 || employeeIds.length > 3) {
            throw new InvalidInputException("Select 2 or 3 employees to compare.");
        }
        for (int i = 0; i < employeeIds.length; i++) {
            for (int j = i + 1; j < employeeIds.length; j++) {
                if (employeeIds[i].equalsIgnoreCase(employeeIds[j])) {
                    throw new InvalidInputException("Each employee can only be selected once.");
                }
            }
        }

        // Assess every candidate and give them an anonymous label (A, B, C)
        int n = employeeIds.length;
        PromotionAssessment[] assessments = new PromotionAssessment[n];
        String[] labels = new String[n];
        String profiles = "";
        for (int i = 0; i < n; i++) {
            assessments[i] = promotionService.check(employeeIds[i]);
            labels[i] = String.valueOf((char) ('A' + i));
            profiles += buildAnonymisedProfile(assessments[i], "Candidate " + labels[i]) + "\n";
        }

        String system = "You are an HR analytics assistant helping a human HR manager choose between "
                + "candidates for ONE promotion slot. You only see anonymised performance data. "
                + "Your output is a recommendation; the manager makes the final decision. "
                + "Reply in the required JSON format: rank every candidate exactly once (rank 1 = strongest) "
                + "with 1-2 sentences of reasoning each, plus a 2-3 sentence summary.";
        String user = "Rank these candidates for one promotion slot.\n\n" + profiles;

        String header = JsonUtil.pair("model", getModel()) + ","
                + JsonUtil.pair("anonymisedProfiles", profiles.trim()) + ",";

        String apiKey = readApiKey();
        if (apiKey == null) {
            return ruleBasedComparison(header, assessments, labels, "No GROQ_API_KEY configured");
        }
        try {
            String content = callGroq(apiKey, system, user, COMPARE_SCHEMA);
            JsonValue answer = tryParseObject(content);
            JsonValue ranking = answer == null ? null : answer.get("ranking");
            if (ranking == null || !ranking.isArray() || ranking.size() == 0) {
                return "{" + header + JsonUtil.pair("source", "ai-raw") + ","
                        + JsonUtil.pair("message", "AI replied in an unexpected format, so the raw text is shown") + ","
                        + JsonUtil.pairRaw("ranking", "[]") + ","
                        + JsonUtil.pair("rawText", content) + "}";
            }

            // Map "Candidate A/B/C" back to our real employees
            String[] items = new String[ranking.size()];
            int count = 0;
            for (int i = 0; i < ranking.size(); i++) {
                JsonValue entry = ranking.at(i);
                String letter = textOrEmpty(entry.getString("candidate")).replace("Candidate", "").trim();
                int index = letter.isEmpty() ? -1 : letter.toUpperCase().charAt(0) - 'A';
                if (index < 0 || index >= n) {
                    continue; // ignore anything that doesn't match a candidate
                }
                double rank = entry.get("rank") == null ? i + 1 : entry.get("rank").asDouble();
                items[count++] = rankingEntry((int) (Double.isNaN(rank) ? i + 1 : rank), labels[index],
                        assessments[index], textOrEmpty(entry.getString("reasoning")));
            }
            return "{" + header
                    + JsonUtil.pair("source", "ai") + ","
                    + JsonUtil.pair("message", "AI comparison. The final decision is yours.") + ","
                    + JsonUtil.pair("summary", textOrEmpty(answer.getString("summary"))) + ","
                    + JsonUtil.pairRaw("ranking", JsonUtil.array(items, count))
                    + "}";
        } catch (Exception e) {
            System.err.println("AI compare failed: " + e);
            return ruleBasedComparison(header, assessments, labels, shortError(e));
        }
    }

    // =======================================================================
    // Anonymised profile – the ONLY employee data that ever leaves the server
    // =======================================================================

    /**
     * Builds a plain-text profile with performance data only.
     * Deliberately excludes: name, gender, age, race, email, ID, department.
     */
    String buildAnonymisedProfile(PromotionAssessment a, String label) {
        Employee e = a.getEmployee();
        StringBuilder sb = new StringBuilder();
        sb.append(label).append(":\n");
        sb.append("- Employment type: ").append(e.getTypeLabel()).append('\n');
        sb.append("- Current grade: G").append(e.getGrade());
        if (a.getTargetGrade() != null) {
            sb.append(a.isConversion() ? " (intern, would convert to full-time G1)"
                                       : " (candidate for G" + a.getTargetGrade().getLevel() + ")");
        }
        sb.append('\n');
        sb.append("- Months of service: ").append(a.getContext().getMonthsOfService())
          .append(", months at current grade: ").append(a.getContext().getMonthsAtGrade()).append('\n');

        Review[] reviews = a.getReviews();
        if (reviews.length == 0) {
            sb.append("- Review history: none yet\n");
        } else {
            sb.append("- Review history (oldest to newest, each KPI 1-5):\n");
            for (Review r : reviews) {
                sb.append("  ").append(r.getPeriod()).append(": overall ").append(JsonUtil.number(r.getOverall()))
                  .append(" (quality ").append(r.getQuality()).append(", delivery ").append(r.getDelivery())
                  .append(", teamwork ").append(r.getTeamwork()).append(", attendance ").append(r.getAttendance())
                  .append(")\n");
            }
        }
        sb.append("- Leave this year: annual ").append(a.getLeaveBalance().getAnnualUsed()).append(" of ")
          .append(a.getLeaveBalance().getEntitlement()).append(" days; unplanned (medical/emergency) in last 12 months: ")
          .append(a.getUnplannedLeaveDays()).append(" days\n");

        ReadinessResult r = a.getReadiness();
        sb.append("- Rule-based readiness score: ").append(r.getTotal()).append("/100 (");
        for (int i = 0; i < r.getCount(); i++) {
            sb.append(i > 0 ? "; " : "").append(r.getName(i)).append(' ')
              .append(JsonUtil.number(r.getPoints(i))).append('/').append(r.getMaxPoints(i))
              .append(" - ").append(r.getDetail(i));
        }
        sb.append(")\n");
        sb.append("- Formal promotion rules: ").append(a.isEligible() ? "all passed" : "NOT all passed").append('\n');
        for (RuleCheck c : a.getChecks()) {
            sb.append("  [").append(c.isPassed() ? "PASS" : "FAIL").append("] ").append(c.getName())
              .append(": ").append(c.getDetail()).append('\n');
        }
        return sb.toString();
    }

    // =======================================================================
    // Groq HTTP call
    // =======================================================================

    /** Sends the chat request and returns the model's reply text. Throws on any failure. */
    private String callGroq(String apiKey, String systemPrompt, String userPrompt, String jsonSchema) throws Exception {
        String body = "{"
                + JsonUtil.pair("model", getModel()) + ","
                + JsonUtil.pairRaw("messages", "["
                    + "{" + JsonUtil.pair("role", "system") + "," + JsonUtil.pair("content", systemPrompt) + "},"
                    + "{" + JsonUtil.pair("role", "user") + "," + JsonUtil.pair("content", userPrompt) + "}"
                    + "]") + ","
                + JsonUtil.pair("temperature", 0.3) + ","
                + JsonUtil.pair("reasoning_effort", "low") + ","
                // Strict JSON-schema mode: Groq guarantees the reply matches our shape exactly
                + JsonUtil.pairRaw("response_format", "{\"type\":\"json_schema\",\"json_schema\":" + jsonSchema + "}")
                + "}";

        // The -Dgroq.endpoint=... JVM option is only for testing against a local mock server.
        String endpoint = System.getProperty("groq.endpoint", ENDPOINT);
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        // Groq checks the reply against our schema. A small model sometimes leaves out a field,
        // and Groq then answers HTTP 400 "json_validate_failed". That is random, so we simply try again.
        HttpResponse<String> response = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) break;
            String detail = response.body();
            boolean schemaMiss = response.statusCode() == 400 && detail.contains("json_validate_failed");
            boolean busy = response.statusCode() == 429 || response.statusCode() >= 500;
            if ((schemaMiss || busy) && attempt < MAX_ATTEMPTS) {
                System.err.println("Groq attempt " + attempt + " failed (HTTP " + response.statusCode() + "), retrying");
                if (busy) Thread.sleep(retryDelayMillis(response));
                continue;
            }
            if (schemaMiss) {
                throw new Exception("the AI reply was incomplete " + MAX_ATTEMPTS + " times in a row");
            }
            if (busy) {
                throw new Exception("the AI service is busy (HTTP " + response.statusCode() + ")");
            }
            if (detail.length() > 200) detail = detail.substring(0, 200);
            throw new Exception("Groq returned HTTP " + response.statusCode() + ": " + detail);
        }

        // Response shape: { "choices": [ { "message": { "content": "..." } } ] }
        JsonValue root = JsonParser.parse(response.body());
        JsonValue choices = root.get("choices");
        if (choices == null || choices.size() == 0) {
            throw new Exception("Groq response had no choices");
        }
        String content = choices.at(0).get("message").getString("content");
        if (content == null || content.trim().isEmpty()) {
            throw new Exception("Groq returned an empty answer");
        }
        return content.trim();
    }

    /** The API key: environment variable GROQ_API_KEY, else backend/config.txt. Null if none. */
    private String readApiKey() {
        return readSetting("GROQ_API_KEY");
    }

    /** The model: GROQ_MODEL from the environment or config.txt, else DEFAULT_MODEL. */
    public static String getModel() {
        String model = readSetting("GROQ_MODEL");
        return model == null ? DEFAULT_MODEL : model;
    }

    /**
     * Reads a setting, first from the environment, then from a NAME=value line
     * in backend/config.txt. Read on every request, so edits apply without a restart.
     */
    private static String readSetting(String name) {
        String value = System.getenv(name);
        if (value != null && !value.trim().isEmpty()) {
            return value.trim();
        }
        File config = new File("config.txt");
        if (!config.exists()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(config))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.startsWith(name + "=")) {
                    String found = line.substring(name.length() + 1).trim();
                    return found.isEmpty() ? null : found;
                }
            }
        } catch (Exception e) {
            System.err.println("Could not read config.txt: " + e.getMessage());
        }
        return null;
    }

    // =======================================================================
    // Rule-based fallback (no AI)
    // =======================================================================

    /** Same fields as the AI report, but worked out from the rules and readiness score. */
    private String ruleBasedReportFields(PromotionAssessment a, String reason) {
        int score = a.getReadiness().getTotal();
        String recommendation;
        if (a.isEligible() && score >= 70) recommendation = "Ready";
        else if (a.isEligible() || score >= 55) recommendation = "Almost Ready";
        else recommendation = "Not Yet";

        // Average each KPI over the last (up to) 4 reviews
        Review[] reviews = a.getReviews();
        int n = Math.min(4, reviews.length);
        double[] kpi = new double[4];
        for (int i = reviews.length - n; i < reviews.length; i++) {
            kpi[0] += reviews[i].getQuality();
            kpi[1] += reviews[i].getDelivery();
            kpi[2] += reviews[i].getTeamwork();
            kpi[3] += reviews[i].getAttendance();
        }
        int[] order = { 0, 1, 2, 3 }; // KPI indexes, sorted best -> worst below
        if (n > 0) {
            for (int i = 0; i < 4; i++) kpi[i] /= n;
            for (int i = 1; i < 4; i++) {           // insertion sort by average, descending
                int cur = order[i];
                int j = i - 1;
                while (j >= 0 && kpi[order[j]] < kpi[cur]) {
                    order[j + 1] = order[j];
                    j--;
                }
                order[j + 1] = cur;
            }
        }

        String[] strengths = new String[3];
        String[] areas = new String[3];
        int s = 0, d = 0;
        for (int i = 0; i < 3 && n > 0; i++) {        // best KPIs, only if they are actually good (≥ 3.5)
            if (kpi[order[i]] >= 3.5) {
                strengths[s++] = KPI_NAMES[order[i]] + " averaging " + JsonUtil.number(kpi[order[i]]) + "/5";
            }
        }
        if (s < 3 && n >= 2 && reviews[reviews.length - 1].getOverall() > reviews[reviews.length - n].getOverall()) {
            strengths[s++] = "Review scores are improving quarter on quarter";
        }
        if (s < 3 && a.getContext().getMonthsOfService() >= 12) {
            strengths[s++] = a.getContext().getMonthsOfService() + " months of service with the company";
        }
        if (s < 3 && a.getUnplannedLeaveDays() <= 2) {
            strengths[s++] = "Reliable attendance with little unplanned leave";
        }
        if (s == 0) {
            strengths[s++] = "Not enough review data yet to identify strengths";
        }
        for (RuleCheck c : a.getChecks()) {          // failed rules first
            if (!c.isPassed() && d < 3) areas[d++] = c.getDetail();
        }
        for (int i = 3; i >= 0 && d < 3 && n > 0; i--) { // then the weakest KPIs (below 4)
            if (kpi[order[i]] < 4) {
                areas[d++] = "Improve " + KPI_NAMES[order[i]].toLowerCase() + " (currently "
                        + JsonUtil.number(kpi[order[i]]) + "/5)";
            }
        }
        if (n < 2 && d < 3) areas[d++] = "Build a longer review record (at least two quarterly reviews)";
        boolean topGrade = a.getEmployee().getGrade() >= Employee.TOP_GRADE;
        if (d < 3) areas[d++] = topGrade
                ? "Keep sharing expertise across teams to grow the next senior staff"
                : "Take on stretch responsibilities expected at the next grade";
        if (d < 3) areas[d++] = "Mentor colleagues to show leadership readiness";

        String justification = "Rule-based readiness score is " + score + "/100 (" + a.getReadiness().getBand() + "). "
                + (a.isEligible() ? "All formal promotion rules are met." : a.getReason());

        return JsonUtil.pair("source", "rule-based") + ","
                + JsonUtil.pair("message", FALLBACK_MESSAGE) + ","
                + JsonUtil.pair("aiError", reason) + ","
                + JsonUtil.pair("recommendation", recommendation) + ","
                + JsonUtil.pairRaw("strengths", JsonUtil.stringArray(strengths, s)) + ","
                + JsonUtil.pairRaw("developmentAreas", JsonUtil.stringArray(areas, d)) + ","
                + JsonUtil.pair("justification", justification);
    }

    /** Ranks candidates by eligibility first, then readiness score. */
    private String ruleBasedComparison(String header, PromotionAssessment[] list, String[] labels, String reason) {
        int n = list.length;
        int[] order = new int[n];
        for (int i = 0; i < n; i++) order[i] = i;
        for (int i = 1; i < n; i++) {                // insertion sort, best first
            int cur = order[i];
            int j = i - 1;
            while (j >= 0 && sortValue(list[order[j]]) < sortValue(list[cur])) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = cur;
        }
        String[] items = new String[n];
        for (int r = 0; r < n; r++) {
            PromotionAssessment a = list[order[r]];
            String reasoning = "Readiness " + a.getReadiness().getTotal() + "/100. "
                    + (a.isEligible() ? "Meets all promotion rules." : "Does not meet all rules: " + firstFailedRule(a) + ".");
            items[r] = rankingEntry(r + 1, labels[order[r]], a, reasoning);
        }
        PromotionAssessment best = list[order[0]];
        String summary = best.getEmployee().getName() + " ranks first on the rule-based assessment ("
                + best.getReadiness().getTotal() + "/100" + (best.isEligible() ? ", eligible" : ", not yet eligible") + ").";
        return "{" + header
                + JsonUtil.pair("source", "rule-based") + ","
                + JsonUtil.pair("message", FALLBACK_MESSAGE) + ","
                + JsonUtil.pair("aiError", reason) + ","
                + JsonUtil.pair("summary", summary) + ","
                + JsonUtil.pairRaw("ranking", JsonUtil.array(items, n))
                + "}";
    }

    private double sortValue(PromotionAssessment a) {
        return (a.isEligible() ? 1000 : 0) + a.getReadiness().getTotal();
    }

    private String firstFailedRule(PromotionAssessment a) {
        for (RuleCheck c : a.getChecks()) {
            if (!c.isPassed()) return c.getDetail();
        }
        return "";
    }

    /** One ranked candidate, with real employee details added back on our side. */
    private String rankingEntry(int rank, String label, PromotionAssessment a, String reasoning) {
        Employee e = a.getEmployee();
        return "{" + JsonUtil.pair("rank", rank) + "," + JsonUtil.pair("candidate", "Candidate " + label) + ","
                + JsonUtil.pair("employeeId", e.getId()) + "," + JsonUtil.pair("name", e.getName()) + ","
                + JsonUtil.pair("department", e.getDepartment()) + "," + JsonUtil.pair("typeLabel", e.getTypeLabel()) + ","
                + JsonUtil.pair("gradeCode", "G" + e.getGrade()) + ","
                + JsonUtil.pair("readinessScore", a.getReadiness().getTotal()) + ","
                + JsonUtil.pair("eligible", a.isEligible()) + ","
                + JsonUtil.pair("reasoning", reasoning) + "}";
    }

    // ---- small helpers --------------------------------------------------------

    /** Parses the model's reply as a JSON object (ignoring ```json fences). Null if impossible. */
    private JsonValue tryParseObject(String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            JsonValue v = JsonParser.parse(content.substring(start, end + 1));
            return v.isObject() ? v : null;
        } catch (InvalidInputException e) {
            return null;
        }
    }

    /** True if the AI reply has every field of the report with real content. */
    private boolean isCompleteReport(JsonValue answer) {
        if (answer == null || answer.getString("recommendation") == null) return false;
        JsonValue strengths = answer.get("strengths");
        JsonValue areas = answer.get("developmentAreas");
        String justification = answer.getString("justification");
        return strengths != null && strengths.isArray() && strengths.size() > 0
                && areas != null && areas.isArray() && areas.size() > 0
                && justification != null && !justification.trim().isEmpty();
    }

    /** Converts a JSON array of strings from the AI into our own JSON array (max 3). */
    private String stringList(JsonValue arr) {
        if (arr == null || !arr.isArray()) return "[]";
        int n = Math.min(3, arr.size());
        String[] values = new String[n];
        int count = 0;
        for (int i = 0; i < n; i++) {
            String text = arr.at(i).asString();
            if (text != null) values[count++] = text;
        }
        return JsonUtil.stringArray(values, count);
    }

    private String normaliseRecommendation(String rec) {
        String r = rec.toLowerCase();
        if (r.contains("almost")) return "Almost Ready";
        if (r.contains("not")) return "Not Yet";
        if (r.contains("ready")) return "Ready";
        return rec;
    }

    private String textOrEmpty(String s) {
        return s == null ? "" : s;
    }

    /** How long to wait before retrying a rate-limited call: Groq's retry-after header, capped at 5 seconds. */
    private long retryDelayMillis(HttpResponse<String> response) {
        String header = response.headers().firstValue("retry-after").orElse("1");
        double seconds;
        try {
            seconds = Double.parseDouble(header.trim());
        } catch (NumberFormatException e) {
            seconds = 1;
        }
        return (long) (Math.max(0.5, Math.min(5, seconds)) * 1000);
    }

    private String shortError(Exception e) {
        if (e instanceof java.net.http.HttpTimeoutException) {
            return "AI request timed out after " + TIMEOUT_SECONDS + " seconds";
        }
        String msg = e.getMessage();
        return msg == null ? e.getClass().getSimpleName() : msg;
    }
}
