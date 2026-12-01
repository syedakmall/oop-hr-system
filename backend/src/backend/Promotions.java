package backend;

import backend.HrException.EmployeeNotFoundException;
import backend.HrException.InvalidInputException;
import backend.HrException.NotEligibleForPromotionException;
import java.time.LocalDate;

// Promotion check, readiness score (0-100) and promoting
public class Promotions {

    // One part of the readiness score, e.g. 41.25 of 50
    public record Part(String name, double points, int max, String detail) {
        String toJson() {
            return Json.obj("name", name, "points", points, "max", max, "detail", detail);
        }
    }

    // Readiness 0-100: reviews 50, trend 20, tenure 15, attendance 15
    public record Readiness(Part[] parts) {
        int total() {
            double sum = 0;
            for (Part p : parts) sum += p.points();
            return (int) Math.round(sum);
        }

        String band() {
            if (total() >= 75) return "Strong";
            if (total() >= 55) return "Developing";
            return "Needs development";
        }

        String toJson() {
            String[] items = new String[parts.length];
            for (int i = 0; i < parts.length; i++) items[i] = parts[i].toJson();
            return Json.obj("total", total(), "band", band(), "components", Json.raw(Json.array(items, items.length)));
        }
    }

    // Everything worked out about one employee's promotion
    public record Assessment(Employee employee, Employee.Rule[] checks, boolean eligible, String reason,
                             Readiness readiness, Review[] reviews, int unplannedLeaveDays, Employee.Facts facts,
                             Grade currentGrade, Grade targetGrade, boolean conversion) {

        // 10% raise (band minimum for interns), kept in the band, rounded to RM 50
        double suggestedSalary() {
            if (targetGrade == null) return 0;
            double s = conversion ? targetGrade.minSalary() : employee.getSalary() * 1.10;
            s = Math.max(targetGrade.minSalary(), Math.min(targetGrade.maxSalary(), s));
            return Math.round(s / 50.0) * 50.0;
        }

        String toJson() {
            return Json.obj("employee", Json.raw(employee.toJson()), "eligible", eligible, "reason", reason,
                    "promotionType", conversion ? "Conversion to full-time" : "Grade promotion",
                    "checks", Json.raw(Hr.rulesJson(checks)), "readiness", Json.raw(readiness.toJson()),
                    "currentGrade", Json.raw(currentGrade == null ? "null" : currentGrade.toJson()),
                    "targetGrade", Json.raw(targetGrade == null ? "null" : targetGrade.toJson()),
                    "suggestedSalary", suggestedSalary(), "checkedOn", Data.text(LocalDate.now()));
        }
    }

    static Assessment check(String employeeId) throws EmployeeNotFoundException {
        return assess(Data.getEmployee(employeeId));
    }

    // Checks the rules. A failed rule is caught so HR still sees the checklist.
    static Assessment assess(Employee e) {
        LocalDate today = LocalDate.now();
        Review[] reviews = Data.reviewsOf(e.getId());
        Employee.Facts facts = facts(e, reviews, today);

        Employee.Rule[] checks;
        boolean eligible = true;
        String reason = "";
        try {
            checks = e.checkPromotionEligibility(facts);
        } catch (NotEligibleForPromotionException notYet) {
            checks = notYet.checks;
            eligible = false;
            reason = notYet.getMessage();
        }

        if (!e.isActive()) { // a deactivated employee can never be promoted: add that as the first rule
            Employee.Rule[] withActive = new Employee.Rule[checks.length + 1];
            withActive[0] = new Employee.Rule("Employee is active", false, "Employee is deactivated");
            for (int i = 0; i < checks.length; i++) withActive[i + 1] = checks[i];
            checks = withActive;
            eligible = false;
            reason = e.getId() + " is deactivated and cannot be promoted.";
        }

        int unplanned = Hr.unplannedDaysLastYear(e.getId(), today);
        boolean conversion = e instanceof Intern;
        Grade target = Data.grade(conversion ? 1 : e.getGrade() + 1);
        return new Assessment(e, checks, eligible, reason, readiness(e, reviews, unplanned, today), reviews,
                unplanned, facts, Data.grade(e.getGrade()), target, conversion);
    }

    // The numbers the promotion rules need.
    static Employee.Facts facts(Employee e, Review[] reviews, LocalDate today) {
        int n = reviews.length;
        double lastTwo = n >= 2 ? (reviews[n - 1].overall() + reviews[n - 2].overall()) / 2 : 0;
        double all = 0;
        for (Review r : reviews) all += r.overall();
        if (n > 0) all /= n;
        Promotion[] past = Data.promotionsOf(e.getId()); // newest first
        int sincePromotion = past.length == 0 ? -1 : Hr.monthsBetween(past[0].date(), today);
        return new Employee.Facts(Hr.monthsBetween(e.getJoinDate(), today), Hr.monthsBetween(e.getGradeStartDate(), today),
                n, lastTwo, all, sincePromotion, n == 0 ? 0 : reviews[n - 1].overall());
    }

    // Readiness score from the last 4 reviews (no AI)
    static Readiness readiness(Employee e, Review[] reviews, int unplannedDays, LocalDate today) {
        int n = Math.min(4, reviews.length);
        Review[] recent = new Review[n];
        for (int i = 0; i < n; i++) recent[i] = reviews[reviews.length - n + i];
        Part[] parts = new Part[4];

        // 1) review average (50)
        if (n == 0) {
            parts[0] = new Part("Review average", 0, 50, "No reviews yet");
        } else {
            double sum = 0;
            for (Review r : recent) sum += r.overall();
            parts[0] = new Part("Review average", scale(sum / n, 50), 50,
                    "Average " + Json.number(sum / n) + "/5 over the last " + n + " review(s)");
        }

        // 2) score trend (20): 10 is neutral, +/-10 per point of change
        if (n < 2) {
            parts[1] = new Part("Score trend", n == 0 ? 0 : 10, 20,
                    n == 0 ? "No reviews yet" : "Only one review, so the trend is treated as neutral");
        } else {
            double change = recent[n - 1].overall() - recent[0].overall();
            String direction = change > 0 ? "Improving" : change < 0 ? "Declining" : "Stable";
            parts[1] = new Part("Score trend", 10 + Math.max(-1, Math.min(1, change)) * 10, 20,
                    direction + " (" + (change >= 0 ? "+" : "") + Json.number(change) + " from "
                    + recent[0].period() + " to " + recent[n - 1].period() + ")");
        }

        // 3) tenure (15): full marks at 24 months
        boolean intern = e instanceof Intern;
        int months = Math.max(0, Hr.monthsBetween(intern ? e.getJoinDate() : e.getGradeStartDate(), today));
        parts[2] = new Part("Tenure", Math.min(months, 24) / 24.0 * 15, 15,
                months + " month(s) " + (intern ? "of internship" : "at G" + e.getGrade()) + " (full marks at 24)");

        // 4) attendance score (10) + little unplanned leave (5)
        double attendance = 0;
        String attendanceText = "No attendance scores yet";
        if (n > 0) {
            double sum = 0;
            for (Review r : recent) sum += r.attendance();
            attendance = scale(sum / n, 10);
            attendanceText = "Attendance KPI " + Json.number(sum / n) + "/5";
        }
        int leavePoints = unplannedDays <= 2 ? 5 : unplannedDays <= 5 ? 3 : unplannedDays <= 10 ? 1 : 0;
        parts[3] = new Part("Attendance & leave", attendance + leavePoints, 15,
                attendanceText + ", " + unplannedDays + " unplanned leave day(s) in 12 months");
        return new Readiness(parts);
    }

    // A 1-5 score as 0 to max points (1 gives 0, 5 gives max).
    private static double scale(double score, int max) {
        return Math.max(0, (score - 1) / 4.0 * max);
    }

    // Promotes an employee, or converts an intern to full-time
    static Promotion promote(String employeeId, double newSalary, String note) throws HrException {
        Employee e = Data.getEmployee(employeeId);
        Hr.requireActive(e);
        if (Double.isNaN(newSalary) || newSalary <= 0) {
            throw new InvalidInputException("New salary must be a number greater than 0.");
        }
        LocalDate today = LocalDate.now();
        // not caught here: the website gets the error
        Employee.Rule[] checks = e.checkPromotionEligibility(facts(e, Data.reviewsOf(e.getId()), today));

        boolean conversion = e instanceof Intern;
        int newGrade = conversion ? 1 : e.getGrade() + 1;
        Grade band = Data.grade(newGrade);
        if (!band.fits(newSalary)) {
            throw new NotEligibleForPromotionException("New salary RM " + Json.number(newSalary) + " is outside the "
                    + band.code() + " band (" + band.band() + ").", checks);
        }
        if (!conversion && newSalary < e.getSalary()) {
            throw new InvalidInputException("New salary cannot be lower than the current salary (RM "
                    + Json.number(e.getSalary()) + ").");
        }

        int oldGrade = e.getGrade();
        double oldSalary = e.getSalary();
        String defaultNote;
        if (conversion) {
            // replace the Intern with a FullTimeEmployee (same ID)
            e = new FullTimeEmployee(e.getId(), e.getName(), e.getEmail(), e.getDepartment(),
                    e.getPosition().replace("Intern", "Executive").trim(), 1, newSalary, e.getJoinDate(), today,
                    true, FullTimeEmployee.DEFAULT_ALLOWANCE);
            Data.replace(e);
            defaultNote = "Converted from Intern to Full-time";
        } else {
            e.setGrade(newGrade);
            e.setSalary(newSalary);
            e.setGradeStartDate(today);
            defaultNote = "Promoted from G" + oldGrade + " to G" + newGrade;
        }
        Promotion p = new Promotion(Data.nextPromotionId(), e.getId(), oldGrade, newGrade, oldSalary, newSalary, today,
                note == null || note.trim().isEmpty() ? defaultNote : note.trim());
        Data.add(p);
        Data.saveEmployees();
        Data.savePromotions();
        return p;
    }

    // Promotion history, newest first
    static String historyJson(String employeeId) throws EmployeeNotFoundException {
        if (employeeId != null && !employeeId.isEmpty()) Data.getEmployee(employeeId);
        else employeeId = null;
        Promotion[] list = Data.promotionsOf(employeeId);
        String[] items = new String[list.length];
        for (int i = 0; i < list.length; i++) items[i] = list[i].toJsonWithName();
        return Json.array(items, items.length);
    }
}
