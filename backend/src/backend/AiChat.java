package backend;

import backend.HrException.InvalidInputException;
import java.time.LocalDate;

// Ask HR, promotion coach and Ask about my record
public class AiChat {
    public static final int MAX_QUESTION = 300;

    // ---- Ask HR ----
    // Only the question goes to the AI. It returns filters and the search runs here.

    private static final String HR_QUERY_FORMAT = "{\"department\": \"Any\" or a department, "
            + "\"employmentType\": \"Any\" or \"FULL_TIME\" or \"CONTRACT\" or \"INTERN\", "
            + "\"minGrade\": 1, \"maxGrade\": 5, \"readyForPromotionOnly\": false, "
            + "\"minReadiness\": 0, \"maxReadiness\": 100, \"minScore\": 0, \"maxScore\": 5, "
            + "\"status\": \"active\" or \"inactive\" or \"all\", "
            + "\"sortBy\": \"readiness\" or \"score\" or \"name\" or \"grade\" or \"service\", "
            + "\"descending\": true, \"limit\": 0, \"explanation\": \"one short sentence\"}";

    // Search filters for an Ask HR question
    static class Filters {
        static final String[] SORTS = { "readiness", "score", "name", "grade", "service" };
        static final String[] STATUSES = { "active", "inactive", "all" };

        String department = "";   // "" means any
        String type = "";         // FULL_TIME, CONTRACT, INTERN or "" for any
        int minGrade = 1, maxGrade = 5;
        boolean readyOnly = false; // only people who meet every promotion rule
        int minReadiness = 0, maxReadiness = 100;
        double minScore = 0, maxScore = 5; // latest review score
        String status = "active";
        String sortBy = "readiness";
        boolean descending = true;
        int limit = 0;            // 0 means no limit

        boolean matches(Employee e, boolean eligible, int readiness, double latestScore) {
            if (status.equals("active") && !e.isActive()) return false;
            if (status.equals("inactive") && e.isActive()) return false;
            if (!department.isEmpty() && !department.equalsIgnoreCase(e.getDepartment())) return false;
            if (!type.isEmpty() && !type.equals(e.getType())) return false;
            if (e.getGrade() < minGrade || e.getGrade() > maxGrade) return false;
            if (readyOnly && !eligible) return false;
            if (readiness < minReadiness || readiness > maxReadiness) return false;
            boolean scoreFilter = minScore > 0 || maxScore < 5;
            if (scoreFilter && Double.isNaN(latestScore)) return false; // no review yet
            return !scoreFilter || (latestScore >= minScore && latestScore <= maxScore);
        }

        // Puts every value back inside its range (the AI may send odd values).
        void tidy() {
            minGrade = Math.max(1, Math.min(5, minGrade));
            maxGrade = Math.max(minGrade, Math.min(5, maxGrade));
            minReadiness = Math.max(0, Math.min(100, minReadiness));
            maxReadiness = Math.max(minReadiness, Math.min(100, maxReadiness));
            minScore = Math.max(0, Math.min(5, minScore));
            maxScore = Math.max(minScore, Math.min(5, maxScore));
            limit = Math.max(0, Math.min(50, limit));
            if (!isOneOf(sortBy, SORTS)) sortBy = "readiness";
            if (!isOneOf(status, STATUSES)) status = "active";
            if (department.equalsIgnoreCase("any")) department = "";
            if (type.equalsIgnoreCase("any")) type = "";
        }

        // The filters as readable text
        String describe() {
            String t = "";
            t = add(t, status.equals("active") ? "" : status.equals("inactive") ? "inactive staff" : "active and inactive");
            t = add(t, department);
            t = add(t, type.equals("FULL_TIME") ? "full-time" : type.equals("CONTRACT") ? "contract" : type.equals("INTERN") ? "interns" : "");
            t = add(t, minGrade == maxGrade ? "G" + minGrade : minGrade > 1 || maxGrade < 5 ? "G" + minGrade + " to G" + maxGrade : "");
            t = add(t, readyOnly ? "ready for promotion" : "");
            t = add(t, minReadiness > 0 || maxReadiness < 100 ? "readiness " + minReadiness + " to " + maxReadiness : "");
            t = add(t, minScore > 0 || maxScore < 5 ? "latest score " + Json.number(minScore) + " to " + Json.number(maxScore) : "");
            t = add(t, "sorted by " + sortBy + (descending ? ", highest first" : ", lowest first"));
            return add(t, limit > 0 ? "top " + limit : "");
        }

        String toJson() {
            return Json.obj("department", department, "type", type, "minGrade", minGrade, "maxGrade", maxGrade,
                    "readyOnly", readyOnly, "minReadiness", minReadiness, "maxReadiness", maxReadiness,
                    "minScore", minScore, "maxScore", maxScore, "status", status, "sortBy", sortBy,
                    "descending", descending, "limit", limit, "description", describe());
        }

        private static String add(String text, String part) {
            if (part == null || part.isEmpty()) return text;
            return text.isEmpty() ? part : text + " · " + part;
        }
    }

    static String askHr(String question) throws HrException {
        String q = checkQuestion(question, "Who in Engineering is ready for promotion?");
        String system = "You turn an HR manager's question into search filters for the company's employee list. "
                + "You never see employee data. Departments: Engineering, Finance, Marketing, Operations. "
                + "Employment types: FULL_TIME, CONTRACT, INTERN. Grades run from 1 to 5. "
                + "readiness is a 0-100 promotion readiness score; score is the latest review score from 1 to 5; "
                + "readyForPromotionOnly means the person meets every formal promotion rule. "
                + "When the question does not mention something, use the widest value: Any, minGrade 1, maxGrade 5, "
                + "minReadiness 0, maxReadiness 100, minScore 0, maxScore 5, status active, limit 0 (no limit). "
                + "For 'struggling' or 'needs support', sort by score ascending. "
                + "explanation: one short sentence starting with 'Showing' that describes the filters.";
        Filters f = filtersFromAi(AIHelper.askJson(system + "\n\nQuestion: " + q
                + "\n\nReply with only this JSON:\n" + HR_QUERY_FORMAT));
        f.tidy();
        String header = Json.obj("question", q, "model", AIHelper.model(),
                "explanation", "Showing " + f.describe() + ".", "filters", Json.raw(f.toJson()));
        synchronized (Data.class) {
            return Json.extend(header, search(f));
        }
    }

    // The search itself, on our own data. Nothing here is sent anywhere.
    private static Object[] search(Filters f) {
        Employee[] all = Data.allEmployees();
        Promotions.Assessment[] found = new Promotions.Assessment[all.length];
        double[] scores = new double[all.length];
        int n = 0;
        for (Employee e : all) {
            Promotions.Assessment a = Promotions.assess(e);
            Review[] r = a.reviews();
            double latest = r.length == 0 ? Double.NaN : r[r.length - 1].overall();
            if (f.matches(e, a.eligible(), a.readiness().total(), latest)) {
                found[n] = a;
                scores[n] = latest;
                n++;
            }
        }
        for (int i = 1; i < n; i++) { // insertion sort on the two matching arrays
            Promotions.Assessment a = found[i];
            double s = scores[i];
            int j = i - 1;
            while (j >= 0 && comesAfter(f, found[j], scores[j], a, s)) {
                found[j + 1] = found[j];
                scores[j + 1] = scores[j];
                j--;
            }
            found[j + 1] = a;
            scores[j + 1] = s;
        }
        int shown = f.limit > 0 ? Math.min(f.limit, n) : n;
        String[] items = new String[shown];
        for (int i = 0; i < shown; i++) {
            Employee e = found[i].employee();
            items[i] = Json.obj("id", e.getId(), "name", e.getName(), "department", e.getDepartment(),
                    "position", e.getPosition(), "type", e.getType(), "typeLabel", e.getTypeLabel(),
                    "gradeCode", "G" + e.getGrade(), "active", e.isActive(),
                    "latestScore", Json.raw(Json.number(scores[i])),
                    "latestMeetsTarget", scores[i] >= Employee.MIN_PROMOTION_AVERAGE,
                    "readiness", found[i].readiness().total(),
                    "eligible", found[i].eligible(), "monthsOfService", found[i].facts().monthsOfService());
        }
        return new Object[] { "total", n, "results", Json.raw(Json.array(items, shown)) };
    }

    // True if a1 should be listed after a2 in this sort order.
    private static boolean comesAfter(Filters f, Promotions.Assessment a1, double s1, Promotions.Assessment a2, double s2) {
        Employee e1 = a1.employee(), e2 = a2.employee();
        double diff = switch (f.sortBy) {
            case "name" -> e1.getName().compareToIgnoreCase(e2.getName());
            case "score" -> (Double.isNaN(s1) ? -1 : s1) - (Double.isNaN(s2) ? -1 : s2);
            case "grade" -> e1.getGrade() - e2.getGrade();
            case "service" -> a1.facts().monthsOfService() - a2.facts().monthsOfService();
            default -> a1.readiness().total() - a2.readiness().total();
        };
        return f.descending ? diff < 0 : diff > 0;
    }

    private static Filters filtersFromAi(Json.Value a) {
        Filters f = new Filters();
        f.department = text(a, "department", "");
        f.type = text(a, "employmentType", "");
        f.minGrade = (int) number(a, "minGrade", 1);
        f.maxGrade = (int) number(a, "maxGrade", 5);
        f.readyOnly = "true".equals(a.getString("readyForPromotionOnly"));
        f.minReadiness = (int) number(a, "minReadiness", 0);
        f.maxReadiness = (int) number(a, "maxReadiness", 100);
        f.minScore = number(a, "minScore", 0);
        f.maxScore = number(a, "maxScore", 5);
        f.status = text(a, "status", "active");
        f.sortBy = text(a, "sortBy", "readiness");
        f.descending = !"false".equals(a.getString("descending"));
        f.limit = (int) number(a, "limit", 0);
        return f;
    }

    // ---- Path to promotion (coach) ----
    // Each subclass lists what is missing; the AI turns it into a 3-step plan

    private static final String COACH_FORMAT = "{\"summary\": \"2-3 sentences\", "
            + "\"steps\": [{\"title\": \"at most 6 words\", \"detail\": \"at most 25 words\"}, 3 steps in all]}";

    static String coach(String employeeId) throws HrException {
        Promotions.Assessment a;
        String goal, status, profile, header;
        Employee.Gap[] gaps;
        int monthsToGo = 0;
        int weakest;     // index of the weakest KPI, -1 with no reviews
        double weakestAverage = 0;
        synchronized (Data.class) {
            a = Promotions.check(employeeId);
            Employee e = a.employee();
            goal = e.getNextCareerStep();              // polymorphic: each type knows its next step
            gaps = e.findPromotionGaps(a.facts());     // and what is still missing
            if (!e.isActive()) {
                gaps = new Employee.Gap[] { new Employee.Gap("Status", "This employee is deactivated",
                        "Talk to HR about your status", 0, false) };
            }
            status = !e.isActive() ? "inactive" : gaps.length == 0 ? "ready" : "working";
            for (Employee.Gap g : gaps) {
                if (status.equals("working") && !g.canClose()) status = "top-grade";
                monthsToGo = Math.max(monthsToGo, g.monthsToWait());
            }
            weakest = a.reviews().length == 0 ? -1 : 0;
            double[] kpi = Ai.kpiAverages(a.reviews());
            for (int k = 1; k < 4 && weakest >= 0; k++) {
                if (kpi[k] < kpi[weakest]) weakest = k;
            }
            if (weakest >= 0) weakestAverage = kpi[weakest];

            String gapsText = "";
            for (Employee.Gap g : gaps) {
                gapsText += "  - " + g.area() + ": " + g.detail() + " (suggestion: " + g.action() + ")\n";
            }
            profile = Ai.anonymisedProfile(a, "Employee")
                    + "- Next career step: " + goal + "\n"
                    + "- What is still missing:" + (gaps.length == 0 ? " nothing, every rule is met" : "") + "\n"
                    + gapsText
                    + (weakest < 0 ? "" : "- Weakest review area recently: " + Ai.KPI_NAMES[weakest]
                            + " averaging " + Json.number(weakestAverage) + "/5\n");
            String[] gapItems = new String[gaps.length];
            for (int i = 0; i < gaps.length; i++) gapItems[i] = gaps[i].toJson();
            header = Json.obj("employeeId", e.getId(), "employeeName", e.getName(), // name for the website only
                    "model", AIHelper.model(), "goal", goal, "status", status, "monthsToGo", monthsToGo,
                    "readiness", a.readiness().total(), "gaps", Json.raw(Json.array(gapItems, gaps.length)),
                    "anonymisedProfile", profile);
        }

        String system = "You are a supportive career coach inside a company HR app. You speak directly to the "
                + "employee as 'you'. You only see anonymised performance data and a list of gaps that were "
                + "worked out from the company's fixed promotion rules. Be honest and encouraging. Never promise "
                + "a promotion: HR makes the decision. Give exactly 3 steps. "
                + "Steps must be concrete and based only on the data: cover the listed gaps first (quote real numbers "
                + "such as months or scores), then the weakest review area.";
        Json.Value answer = AIHelper.askJson(system + "\n\nWrite this employee's path to their next career step.\n\n"
                + profile + "\nReply with only this JSON:\n" + COACH_FORMAT);
        String steps = stepsFromAi(answer.get("steps"));
        String summary = answer.getString("summary");
        if (steps == null || summary == null || summary.trim().isEmpty()) throw AIHelper.badAnswer();
        return Json.extend(header, "summary", summary.trim(), "steps", Json.raw(steps));
    }


    // Up to 3 AI steps as JSON, or null if unusable
    private static String stepsFromAi(Json.Value steps) {
        if (steps == null || !steps.isArray() || steps.size() == 0) return null;
        String[] items = new String[3];
        int count = 0;
        for (int i = 0; i < Math.min(3, steps.size()); i++) {
            String title = steps.at(i).getString("title"), detail = steps.at(i).getString("detail");
            if (title != null && detail != null && !detail.trim().isEmpty()) {
                items[count++] = Json.obj("title", title.trim(), "detail", detail.trim());
            }
        }
        return count == 0 ? null : Json.array(items, count);
    }

    // ---- Ask about my record ----
    // Java looks up only the facts for the question; the AI never sees name, email or ID

    private static final String[] TOPICS = { "leave", "reviews", "promotion", "pay", "profile" };
    private static final String[][] TOPIC_WORDS = { // words that point to each topic, same order as TOPICS
        { "leave", "holiday", "cuti", "day off", "days off", "annual", "medical", "sick", "mc", "emergency", "vacation", "time off", "balance" },
        { "review", "score", "rating", "kpi", "performance", "feedback", "comment", "quality", "delivery", "teamwork", "attendance", "doing" },
        { "promot", "next grade", "eligible", "convert", "career", "ready", "next step", "level up" },
        { "pay", "salary", "gaji", "allowance", "stipend", "earn", "money", "income", "wage" },
        { "join", "how long", "tenure", "contract end", "contract ends", "university", "position", "department", "grade", "my role", "my job" },
    };
    private static final String[] KPI_LOWER = { "quality of work", "delivery", "teamwork", "attendance" };
    private static final String[] MONTHS = { "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec" };

    static String myRecord(String employeeId, String question) throws HrException {
        String q = checkQuestion(question, "How many leave days do I have?");
        String[] facts = new String[40];
        int n = 0;
        String header;
        synchronized (Data.class) {
            Promotions.Assessment a = Promotions.check(employeeId);
            boolean[] asked = topicsOf(q);
            boolean any = false;
            for (boolean b : asked) any |= b;

            // facts for the asked topics (no topic: leave, reviews, promotion)
            String[] topics = new String[TOPICS.length];
            int topicCount = 0;
            for (int t = 0; t < TOPICS.length; t++) {
                if (any ? !asked[t] : t > 2) continue;
                for (String fact : factsFor(t, a)) facts[n++] = fact;
                topics[topicCount++] = TOPICS[t];
            }
            header = Json.obj("question", q, "model", AIHelper.model(), "topics", Json.raw(Json.strings(topics, topicCount)),
                    "facts", Json.raw(Json.strings(facts, n)));
        }

        String system = "You answer an employee's question about their own HR record. You only get facts that "
                + "the HR system looked up for this question. Use only those facts and quote the numbers. "
                + "Speak to them as 'you', in a friendly, plain way, in 1 to 3 short sentences. "
                + "Only say they are ready for promotion when the facts say every rule is met. "
                + "If the question is not about their own HR record, say you can only answer questions about "
                + "their leave, reviews, promotion, pay and profile. If it is about their record but the facts "
                + "do not answer it, say so and suggest asking HR. "
                + "Never promise a promotion or pay rise: HR decides. Reply with the answer text only.";
        String user = "Question: " + q + "\n\nFacts from their record:\n- " + join(facts, n, "\n- ");
        String text = AIHelper.ask(system + "\n\n" + user);
        return Json.extend(header, "answer", text);
    }

    // A question must not be empty or too long. Returns it trimmed.
    private static String checkQuestion(String question, String example) throws InvalidInputException {
        if (question == null || question.trim().isEmpty()) {
            throw new InvalidInputException("Type a question, e.g. \"" + example + "\"");
        }
        if (question.length() > MAX_QUESTION) {
            throw new InvalidInputException("Questions can be at most " + MAX_QUESTION + " characters.");
        }
        return question.trim();
    }

    // Which topics a question is about (simple keyword match).
    static boolean[] topicsOf(String question) {
        String s = " " + question.toLowerCase() + " ";
        boolean[] asked = new boolean[TOPICS.length];
        for (int t = 0; t < TOPICS.length; t++) {
            for (String word : TOPIC_WORDS[t]) {
                if (s.contains(word)) {
                    asked[t] = true;
                    break;
                }
            }
        }
        // "next grade" means promotion, not profile
        if (asked[2] && !s.contains("my grade")) asked[4] = asked[4] && (s.contains("join") || s.contains("how long"));
        return asked;
    }

    // Plain lines from the person's own record. This is all the AI sees.
    private static String[] factsFor(int topic, Promotions.Assessment a) {
        Employee e = a.employee();
        int year = LocalDate.now().getYear();
        switch (TOPICS[topic]) {
            case "leave": {
                int[] used = Hr.leaveUsed(e, year);
                int entitlement = e.getAnnualLeaveEntitlement();
                String last = "No leave recorded";
                Leave latest = latestLeave(e.getId());
                if (latest != null) {
                    last = "Most recent leave: " + latest.type().toLowerCase() + ", " + days(latest.days()) + ", from "
                            + readable(latest.startDate()) + " to " + readable(latest.endDate());
                }
                return new String[] {
                    "Annual leave left in " + year + ": " + days(entitlement - used[0]) + " of " + days(entitlement),
                    "Used in " + year + ": " + days(used[0]) + " annual, " + days(used[1]) + " medical, "
                            + days(used[2]) + " emergency",
                    last,
                };
            }
            case "reviews": {
                Review[] reviews = a.reviews(); // oldest first
                if (reviews.length == 0) return new String[] { "No reviews on record yet" };
                Review latest = reviews[reviews.length - 1];
                String change = reviews.length < 2 ? "This is the first review"
                        : "Previous review (" + reviews[reviews.length - 2].period() + ") scored "
                          + Json.number(reviews[reviews.length - 2].overall()) + "/5";
                int[] k = { latest.quality(), latest.delivery(), latest.teamwork(), latest.attendance() };
                int best = 0, worst = 0;
                for (int i = 1; i < 4; i++) {
                    if (k[i] > k[best]) best = i;
                    if (k[i] < k[worst]) worst = i;
                }
                String comment = latest.comment() == null || latest.comment().isEmpty()
                        ? "No comment on the latest review" : "Manager's comment on the latest review: " + latest.comment();
                return new String[] {
                    "Latest review (" + latest.period() + ") overall score: " + Json.number(latest.overall()) + "/5",
                    "Latest review areas out of 5: quality of work " + k[0] + ", delivery " + k[1] + ", teamwork " + k[2]
                            + ", attendance " + k[3],
                    k[best] == k[worst] ? "All four areas scored the same"
                            : "Strongest area: " + KPI_LOWER[best] + "; area to work on: " + KPI_LOWER[worst],
                    change,
                    comment,
                };
            }
            case "promotion": {
                Employee.Gap[] gaps = e.findPromotionGaps(a.facts()); // polymorphic: each type has its own rules
                String[] out = new String[gaps.length + 3];
                int n = 0;
                out[n++] = "Next career step: " + e.getNextCareerStep();
                out[n++] = "Promotion readiness score: " + a.readiness().total() + "/100";
                if (!e.isActive()) out[n++] = "The record is deactivated, so promotions are paused";
                else if (gaps.length == 0) out[n++] = "Every promotion rule is met; HR makes the final decision";
                for (Employee.Gap g : gaps) out[n++] = "Still missing: " + g.detail() + " (" + g.action() + ")";
                return trim(out, n);
            }
            case "pay": {
                String type = e instanceof FullTimeEmployee ? "full-time" : e instanceof ContractEmployee ? "contract" : "intern";
                String breakdown = e instanceof FullTimeEmployee ft
                        ? "RM " + money(e.getSalary()) + " base salary plus RM " + money(ft.getAllowance()) + " fixed allowance"
                        : e instanceof ContractEmployee ? "a flat monthly contract rate" : "a monthly internship stipend";
                return new String[] {
                    "Monthly pay: RM " + money(e.calculateMonthlyPay()) + " (" + breakdown + ")", // polymorphic pay
                    "Employment type: " + type + ", grade G" + e.getGrade(),
                };
            }
            default: { // profile
                String[] out = new String[4];
                int n = 0;
                out[n++] = "Joined on " + readable(e.getJoinDate()) + ", " + months(a.facts().monthsOfService()) + " ago";
                out[n++] = "Current grade: G" + e.getGrade() + " since " + readable(e.getGradeStartDate());
                out[n++] = "Employment type: " + e.getTypeLabel() + ", " + e.getAnnualLeaveEntitlement() + " annual leave days a year";
                if (e instanceof ContractEmployee c && c.getContractEndDate() != null) {
                    out[n++] = "Contract ends on " + readable(c.getContractEndDate());
                }
                if (e instanceof Intern) out[n++] = "Intern from a partner university";
                return trim(out, n);
            }
        }
    }

    // ---- small helpers ----

    // The first count items of an array, in a new array of exactly that size.
    private static String[] trim(String[] values, int count) {
        String[] result = new String[count];
        Data.copy(values, result, count);
        return result;
    }

    // The leave with the latest start date (the first one wins a tie), or null.
    private static Leave latestLeave(String employeeId) {
        Leave latest = null;
        for (Leave l : Data.leaveOf(employeeId)) {
            if (latest == null || l.startDate().isAfter(latest.startDate())) latest = l;
        }
        return latest;
    }

    // "27 Sep 2022"
    private static String readable(LocalDate date) {
        if (date == null) return "not set";
        return date.getDayOfMonth() + " " + MONTHS[date.getMonthValue() - 1] + " " + date.getYear();
    }

    private static String days(int n) {
        return n + (n == 1 ? " day" : " days");
    }

    private static String months(int n) {
        if (n < 12) return n + (n == 1 ? " month" : " months");
        int y = n / 12, m = n % 12;
        return y + (y == 1 ? " year" : " years") + (m > 0 ? " " + m + (m == 1 ? " month" : " months") : "");
    }

    private static String money(double value) {
        return String.format("%,.0f", value);
    }

    private static String join(String[] parts, int count, String separator) {
        String text = "";
        for (int i = 0; i < count; i++) text += (i == 0 ? "" : separator) + parts[i];
        return text;
    }

    private static String text(Json.Value obj, String key, String fallback) {
        String v = obj.getString(key);
        return v == null ? fallback : v.trim();
    }

    private static double number(Json.Value obj, String key, double fallback) {
        Json.Value v = obj.get(key);
        double d = v == null ? Double.NaN : v.asDouble();
        return Double.isNaN(d) ? fallback : d;
    }

    private static boolean isOneOf(String value, String[] options) {
        for (String o : options) {
            if (o.equals(value)) return true;
        }
        return false;
    }
}
