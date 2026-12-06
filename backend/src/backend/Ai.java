package backend;

import backend.HrException.InvalidInputException;

// AI promotion report and candidate comparison. Only anonymised data is sent, through AIHelper.
public class Ai {
    static final String[] KPI_NAMES = { "Quality of work", "Delivery", "Teamwork", "Attendance" };

    // JSON shapes the AI must reply with
    private static final String REPORT_FORMAT = "{\"recommendation\": \"Ready\" or \"Almost Ready\" or \"Not Yet\", "
            + "\"strengths\": [3 strings], \"developmentAreas\": [3 strings], \"justification\": \"2-3 sentences\"}";
    private static final String COMPARE_FORMAT = "{\"ranking\": [{\"candidate\": \"A\", \"rank\": 1, \"reasoning\": \"1-2 sentences\"}], "
            + "\"summary\": \"2-3 sentences\"}";

    // ---- 1) promotion report for one employee ----

    static String promotionReport(String employeeId) throws HrException {
        Promotions.Assessment a;
        String profile;
        synchronized (Data.class) { // read the data first; the slow AI call happens outside the lock
            a = Promotions.check(employeeId);
            profile = anonymisedProfile(a, "Employee");
        }
        String system = "You are an HR analytics assistant that helps a human HR manager assess promotion "
                + "readiness. You only see anonymised performance data. Base your view only on that data. "
                + "Your output is a recommendation; the manager makes the final decision. "
                + "Give exactly 3 strengths and 3 development areas (each under 20 words).";
        Json.Value answer = AIHelper.askJson(system + "\n\nAssess this employee's promotion readiness.\n\n" + profile
                + "\nReply with only this JSON:\n" + REPORT_FORMAT);
        String recommendation = answer.getString("recommendation");
        String justification = answer.getString("justification");
        if (recommendation == null || justification == null) throw AIHelper.badAnswer();

        return Json.obj("employeeId", a.employee().getId(),
                "employeeName", a.employee().getName(), // for the website only, never sent to the AI
                "model", AIHelper.model(), "eligible", a.eligible(), "readiness", Json.raw(a.readiness().toJson()),
                "anonymisedProfile", profile,
                "recommendation", normaliseRecommendation(recommendation),
                "strengths", Json.raw(firstThree(answer.get("strengths"))),
                "developmentAreas", Json.raw(firstThree(answer.get("developmentAreas"))),
                "justification", justification.trim());
    }

    // ---- 2) compare 2 or 3 candidates for one promotion slot ----

    static String compare(Json.Value ids) throws HrException {
        if (ids == null || !ids.isArray()) throw new InvalidInputException("employeeIds must be a list of 2 or 3 employee IDs.");
        int n = ids.size();
        if (n < 2 || n > 3) throw new InvalidInputException("Select 2 or 3 employees to compare.");
        String[] employeeIds = new String[n];
        for (int i = 0; i < n; i++) {
            employeeIds[i] = ids.at(i).asString();
            if (employeeIds[i] == null || employeeIds[i].trim().isEmpty()) {
                throw new InvalidInputException("employeeIds must only contain employee IDs.");
            }
            for (int j = 0; j < i; j++) {
                if (employeeIds[i].equalsIgnoreCase(employeeIds[j])) {
                    throw new InvalidInputException("Each employee can only be selected once.");
                }
            }
        }

        Promotions.Assessment[] list = new Promotions.Assessment[n];
        String[] labels = new String[n];
        String profiles = "";
        synchronized (Data.class) {
            for (int i = 0; i < n; i++) {
                list[i] = Promotions.check(employeeIds[i]);
                labels[i] = String.valueOf((char) ('A' + i));
                profiles += anonymisedProfile(list[i], "Candidate " + labels[i]) + "\n";
            }
        }
        String system = "You are an HR analytics assistant helping a human HR manager choose between "
                + "candidates for ONE promotion slot. You only see anonymised performance data. "
                + "Your output is a recommendation; the manager makes the final decision. "
                + "Rank every candidate exactly once (rank 1 = strongest).";
        Json.Value answer = AIHelper.askJson(system + "\n\nRank these candidates for one promotion slot.\n\n" + profiles
                + "\nReply with only this JSON:\n" + COMPARE_FORMAT);
        Json.Value ranking = answer.get("ranking");
        if (ranking == null || !ranking.isArray() || ranking.size() == 0) throw AIHelper.badAnswer();

        // map "Candidate A/B/C" back to the real employees, sorted by rank
        String[] items = new String[ranking.size()];
        int[] ranks = new int[ranking.size()];
        boolean[] used = new boolean[n];
        int count = 0;
        for (int i = 0; i < ranking.size(); i++) {
            Json.Value entry = ranking.at(i);
            String letter = orEmpty(entry.getString("candidate")).replace("Candidate", "").trim();
            int index = letter.isEmpty() ? -1 : letter.toUpperCase().charAt(0) - 'A';
            if (index < 0 || index >= n || used[index]) continue; // skip unknown or repeated candidates
            used[index] = true;
            double rank = entry.get("rank") == null ? Double.NaN : entry.get("rank").asDouble();
            int r = Double.isNaN(rank) ? i + 1 : (int) rank;
            int j = count - 1; // insertion sort so rank 1 comes first
            while (j >= 0 && ranks[j] > r) {
                ranks[j + 1] = ranks[j];
                items[j + 1] = items[j];
                j--;
            }
            ranks[j + 1] = r;
            items[j + 1] = rankingEntry(r, labels[index], list[index], orEmpty(entry.getString("reasoning")));
            count++;
        }
        if (count == 0) throw AIHelper.badAnswer();
        return Json.obj("model", AIHelper.model(), "anonymisedProfiles", profiles.trim(),
                "summary", orEmpty(answer.getString("summary")), "ranking", Json.raw(Json.array(items, count)));
    }

    // One ranked candidate with the real employee details
    private static String rankingEntry(int rank, String label, Promotions.Assessment a, String reasoning) {
        Employee e = a.employee();
        return Json.obj("rank", rank, "candidate", "Candidate " + label, "employeeId", e.getId(), "name", e.getName(),
                "department", e.getDepartment(), "typeLabel", e.getTypeLabel(), "gradeCode", "G" + e.getGrade(),
                "readinessScore", a.readiness().total(), "eligible", a.eligible(), "reasoning", reasoning);
    }

    // ---- the anonymised profile: the ONLY employee data that ever leaves the server ----

    // Performance data only: no name, email, ID, gender, age or race
    static String anonymisedProfile(Promotions.Assessment a, String label) {
        Employee e = a.employee();
        StringBuilder sb = new StringBuilder();
        sb.append(label).append(":\n");
        sb.append("- Employment type: ").append(e.getTypeLabel()).append('\n');
        sb.append("- Current grade: G").append(e.getGrade());
        if (a.targetGrade() != null) {
            sb.append(a.conversion() ? " (intern, would convert to full-time G1)"
                    : " (candidate for G" + a.targetGrade().level() + ")");
        }
        sb.append('\n');
        sb.append("- Months of service: ").append(a.facts().monthsOfService())
                .append(", months at current grade: ").append(a.facts().monthsAtGrade()).append('\n');
        if (a.reviews().length == 0) {
            sb.append("- Review history: none yet\n");
        } else {
            sb.append("- Review history (oldest to newest, each KPI 1-5):\n");
            for (Review r : a.reviews()) {
                sb.append("  ").append(r.period()).append(": overall ").append(Json.number(r.overall()))
                        .append(" (quality ").append(r.quality()).append(", delivery ").append(r.delivery())
                        .append(", teamwork ").append(r.teamwork()).append(", attendance ").append(r.attendance())
                        .append(")\n");
            }
        }
        int[] used = Hr.leaveUsed(e, java.time.LocalDate.now().getYear());
        sb.append("- Leave this year: annual ").append(used[0]).append(" of ").append(e.getAnnualLeaveEntitlement())
                .append(" days; unplanned (medical/emergency) in last 12 months: ")
                .append(a.unplannedLeaveDays()).append(" days\n");
        Promotions.Part[] parts = a.readiness().parts();
        sb.append("- Rule-based readiness score: ").append(a.readiness().total()).append("/100 (");
        for (int i = 0; i < parts.length; i++) {
            sb.append(i > 0 ? "; " : "").append(parts[i].name()).append(' ').append(Json.number(parts[i].points()))
                    .append('/').append(parts[i].max()).append(" - ").append(parts[i].detail());
        }
        sb.append(")\n");
        sb.append("- Formal promotion rules: ").append(a.eligible() ? "all passed" : "NOT all passed").append('\n');
        for (Employee.Rule r : a.checks()) {
            sb.append("  [").append(r.passed() ? "PASS" : "FAIL").append("] ").append(r.name())
                    .append(": ").append(r.detail()).append('\n');
        }
        return sb.toString();
    }

    // Average of each KPI over the last 4 reviews
    static double[] kpiAverages(Review[] reviews) {
        int n = Math.min(4, reviews.length);
        double[] kpi = new double[4];
        for (int i = reviews.length - n; i < reviews.length; i++) {
            kpi[0] += reviews[i].quality();
            kpi[1] += reviews[i].delivery();
            kpi[2] += reviews[i].teamwork();
            kpi[3] += reviews[i].attendance();
        }
        if (n > 0) for (int i = 0; i < 4; i++) kpi[i] /= n;
        return kpi;
    }

    // ---- small helpers ----

    // The first 3 strings of a JSON array from the AI, as our own JSON array.
    private static String firstThree(Json.Value list) {
        if (list == null || !list.isArray()) return "[]";
        String[] values = new String[3];
        int count = 0;
        for (int i = 0; i < Math.min(3, list.size()); i++) {
            String text = list.at(i).asString();
            if (text != null) values[count++] = text;
        }
        return Json.strings(values, count);
    }

    private static String normaliseRecommendation(String rec) {
        String r = rec.toLowerCase();
        if (r.contains("almost")) return "Almost Ready";
        if (r.contains("not")) return "Not Yet";
        if (r.contains("ready")) return "Ready";
        return rec;
    }

    static String orEmpty(String s) {
        return s == null ? "" : s;
    }
}
