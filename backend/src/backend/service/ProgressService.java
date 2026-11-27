package backend.service;

import backend.exception.EmployeeNotFoundException;
import backend.exception.InvalidInputException;
import backend.model.Employee;
import backend.model.LeaveRecord;
import backend.model.PromotionRecord;
import backend.model.Review;
import backend.repository.EmployeeRepository;
import backend.repository.LeaveRepository;
import backend.repository.PromotionRepository;
import backend.repository.ReviewRepository;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Progress tracking: how the company (and each person) is doing now compared with
 * one week, one month or one year ago, plus quarterly and monthly trends for charts.
 *
 * Two kinds of comparison are used:
 *   SNAPSHOT  "as of" a date, e.g. average performance score = each active employee's
 *             latest review dated on or before that date. Compared: today vs one period ago.
 *   WINDOW    things that happen during a period, e.g. leave days or reviews completed.
 *             Compared: the last period (ending today) vs the period before it.
 */
public class ProgressService {

    public static final String[] PERIODS = { "week", "month", "year" };
    private static final int TREND_QUARTERS = 8;
    private static final int TREND_MONTHS = 12;

    private final EmployeeRepository employeeRepository;
    private final ReviewRepository reviewRepository;
    private final LeaveRepository leaveRepository;
    private final PromotionRepository promotionRepository;

    public ProgressService(EmployeeRepository employeeRepository, ReviewRepository reviewRepository,
                           LeaveRepository leaveRepository, PromotionRepository promotionRepository) {
        this.employeeRepository = employeeRepository;
        this.reviewRepository = reviewRepository;
        this.leaveRepository = leaveRepository;
        this.promotionRepository = promotionRepository;
    }

    // =======================================================================
    // Company-wide progress
    // =======================================================================

    public String overallJson(String periodText) throws InvalidInputException {
        String period = checkPeriod(periodText);
        LocalDate today = LocalDate.now();
        LocalDate then = back(today, period);          // one period ago
        LocalDate before = back(then, period);         // two periods ago

        Employee[] all = employeeRepository.getAll();
        Review[] reviews = reviewRepository.getAll();
        LeaveRecord[] leave = leaveRepository.getAll();
        PromotionRecord[] promotions = promotionRepository.getAllNewestFirst();

        // ---- headline metrics ----
        String metrics = "["
                + metric("averageScore", "Average performance score", "/ 5", true,
                        averageScore(all, null, today), averageScore(all, null, then)) + ","
                + metric("headcount", "Active employees", "", true,
                        headcount(all, today), headcount(all, then)) + ","
                + metric("reviewsCompleted", "Reviews completed", "", true,
                        reviewsBetween(reviews, then, today), reviewsBetween(reviews, before, then)) + ","
                + metric("unplannedLeave", "Unplanned leave days", "days", false,
                        leaveDays(leave, null, then, today, true), leaveDays(leave, null, before, then, true)) + ","
                + metric("leaveDays", "All leave days", "days", false,
                        leaveDays(leave, null, then, today, false), leaveDays(leave, null, before, then, false)) + ","
                + metric("promotions", "Promotions", "", true,
                        promotionsBetween(promotions, then, today), promotionsBetween(promotions, before, then))
                + "]";

        // ---- department scores now vs then ----
        String[] departments = EmployeeService.DEPARTMENTS;
        String[] deptItems = new String[departments.length];
        for (int i = 0; i < departments.length; i++) {
            deptItems[i] = "{" + JsonUtil.pair("department", departments[i]) + ","
                    + nowThen(averageScore(all, departments[i], today), averageScore(all, departments[i], then)) + "}";
        }

        // ---- every active person: score now vs then ----
        String[] people = new String[all.length];
        int peopleCount = 0;
        for (Employee e : all) {
            if (!e.isActive()) continue;
            Review[] own = reviewRepository.findByEmployee(e.getId());
            people[peopleCount++] = "{" + JsonUtil.pair("id", e.getId()) + ","
                    + JsonUtil.pair("name", e.getName()) + ","
                    + JsonUtil.pair("department", e.getDepartment()) + ","
                    + JsonUtil.pair("gradeCode", "G" + e.getGrade()) + ","
                    + nowThen(latestScore(own, today), latestScore(own, then)) + ","
                    + JsonUtil.pair("leaveDays", leaveDays(leave, e.getId(), then, today, false)) + ","
                    + JsonUtil.pair("leaveDaysBefore", leaveDays(leave, e.getId(), before, then, false)) + "}";
        }

        return "{"
                + JsonUtil.pair("period", period) + ","
                + JsonUtil.pair("today", DateUtil.format(today)) + ","
                + JsonUtil.pair("comparedWith", DateUtil.format(then)) + ","
                + JsonUtil.pairRaw("metrics", metrics) + ","
                + JsonUtil.pairRaw("departments", JsonUtil.array(deptItems, deptItems.length)) + ","
                + JsonUtil.pairRaw("people", JsonUtil.array(people, peopleCount)) + ","
                + JsonUtil.pairRaw("scoreTrend", scoreTrend(all, reviews, today)) + ","
                + JsonUtil.pairRaw("leaveTrend", leaveTrend(leave, null, today))
                + "}";
    }

    // =======================================================================
    // One person's progress
    // =======================================================================

    public String personJson(String employeeId, String periodText)
            throws EmployeeNotFoundException, InvalidInputException {
        String period = checkPeriod(periodText);
        Employee e = employeeRepository.getById(employeeId);
        LocalDate today = LocalDate.now();
        LocalDate then = back(today, period);
        LocalDate before = back(then, period);

        Review[] own = reviewRepository.findByEmployee(e.getId());
        LeaveRecord[] leave = leaveRepository.getAll();
        Review now = latestReview(own, today);
        Review past = latestReview(own, then);

        String[] kpiNames = { "Quality of work", "Delivery", "Teamwork", "Attendance" };
        String[] kpis = new String[4];
        for (int i = 0; i < 4; i++) {
            kpis[i] = "{" + JsonUtil.pair("name", kpiNames[i]) + ","
                    + nowThen(now == null ? Double.NaN : kpi(now, i), past == null ? Double.NaN : kpi(past, i)) + "}";
        }

        // company average for each quarter, so the chart can show the person against everyone
        Employee[] all = employeeRepository.getAll();
        String companyTrend = scoreTrend(all, reviewRepository.getAll(), today);

        String[] history = new String[own.length];
        for (int i = 0; i < own.length; i++) {
            history[i] = "{" + JsonUtil.pair("period", own[i].getPeriod()) + ","
                    + JsonUtil.pair("score", own[i].getOverall()) + "}";
        }

        return "{"
                + JsonUtil.pair("employeeId", e.getId()) + ","
                + JsonUtil.pair("period", period) + ","
                + JsonUtil.pair("comparedWith", DateUtil.format(then)) + ","
                + JsonUtil.pairRaw("score", "{" + nowThen(latestScore(own, today), latestScore(own, then)) + "}") + ","
                + JsonUtil.pairRaw("kpis", JsonUtil.array(kpis, 4)) + ","
                + JsonUtil.pairRaw("leave", "{"
                    + JsonUtil.pair("now", leaveDays(leave, e.getId(), then, today, false)) + ","
                    + JsonUtil.pair("before", leaveDays(leave, e.getId(), before, then, false)) + ","
                    + JsonUtil.pair("unplannedNow", leaveDays(leave, e.getId(), then, today, true)) + ","
                    + JsonUtil.pair("unplannedBefore", leaveDays(leave, e.getId(), before, then, true)) + "}") + ","
                + JsonUtil.pairRaw("history", JsonUtil.array(history, history.length)) + ","
                + JsonUtil.pairRaw("companyTrend", companyTrend) + ","
                + JsonUtil.pairRaw("leaveTrend", leaveTrend(leave, e.getId(), today))
                + "}";
    }

    // =======================================================================
    // Trends for the charts
    // =======================================================================

    /** Average review score per quarter for the last 8 completed quarters, overall and per department. */
    private String scoreTrend(Employee[] all, Review[] reviews, LocalDate today) {
        String[] departments = EmployeeService.DEPARTMENTS;
        int last = today.getYear() * 4 + DateUtil.quarterOf(today) - 2;   // last completed quarter, as a count
        String[] items = new String[TREND_QUARTERS];
        for (int k = 0; k < TREND_QUARTERS; k++) {
            int q = last - (TREND_QUARTERS - 1 - k);
            int year = q / 4;
            int quarter = q % 4 + 1;
            double sum = 0;
            int count = 0;
            double[] deptSum = new double[departments.length];
            int[] deptCount = new int[departments.length];
            for (Review r : reviews) {
                if (r.getYear() != year || r.getQuarter() != quarter) continue;
                Employee e = find(all, r.getEmployeeId());
                if (e == null || !e.isActive()) continue;
                sum += r.getOverall();
                count++;
                for (int d = 0; d < departments.length; d++) {
                    if (departments[d].equalsIgnoreCase(e.getDepartment())) {
                        deptSum[d] += r.getOverall();
                        deptCount[d]++;
                    }
                }
            }
            String[] dept = new String[departments.length];
            for (int d = 0; d < departments.length; d++) {
                dept[d] = "{" + JsonUtil.pair("department", departments[d]) + ","
                        + numberOrNull("average", deptCount[d] == 0 ? Double.NaN : deptSum[d] / deptCount[d]) + "}";
            }
            items[k] = "{" + JsonUtil.pair("period", year + "-Q" + quarter) + ","
                    + numberOrNull("average", count == 0 ? Double.NaN : sum / count) + ","
                    + JsonUtil.pair("reviews", count) + ","
                    + JsonUtil.pairRaw("byDepartment", JsonUtil.array(dept, dept.length)) + "}";
        }
        return JsonUtil.array(items, items.length);
    }

    /** Working days of leave per calendar month for the last 12 months (this month included). */
    private String leaveTrend(LeaveRecord[] leave, String employeeId, LocalDate today) {
        String[] items = new String[TREND_MONTHS];
        LocalDate firstOfThisMonth = today.withDayOfMonth(1);
        for (int k = 0; k < TREND_MONTHS; k++) {
            LocalDate start = firstOfThisMonth.minusMonths(TREND_MONTHS - 1 - k);
            LocalDate end = start.plusMonths(1).minusDays(1);
            if (end.isAfter(today)) end = today;
            items[k] = "{" + JsonUtil.pair("month", start.toString().substring(0, 7)) + ","
                    + JsonUtil.pair("planned", leaveDaysInclusive(leave, employeeId, start, end, false)
                            - leaveDaysInclusive(leave, employeeId, start, end, true)) + ","
                    + JsonUtil.pair("unplanned", leaveDaysInclusive(leave, employeeId, start, end, true)) + "}";
        }
        return JsonUtil.array(items, items.length);
    }

    // =======================================================================
    // Calculations
    // =======================================================================

    /** Average of each active employee's latest review on or before the date (one department, or all if null). */
    private double averageScore(Employee[] all, String department, LocalDate asOf) {
        double sum = 0;
        int count = 0;
        for (Employee e : all) {
            if (!e.isActive()) continue;
            if (department != null && !department.equalsIgnoreCase(e.getDepartment())) continue;
            double s = latestScore(reviewRepository.findByEmployee(e.getId()), asOf);
            if (!Double.isNaN(s)) {
                sum += s;
                count++;
            }
        }
        return count == 0 ? Double.NaN : sum / count;
    }

    private double latestScore(Review[] sortedReviews, LocalDate asOf) {
        Review r = latestReview(sortedReviews, asOf);
        return r == null ? Double.NaN : r.getOverall();
    }

    /** Most recent review dated on or before asOf (list is sorted oldest -> newest). */
    private Review latestReview(Review[] sortedReviews, LocalDate asOf) {
        for (int i = sortedReviews.length - 1; i >= 0; i--) {
            if (!sortedReviews[i].getReviewDate().isAfter(asOf)) return sortedReviews[i];
        }
        return null;
    }

    /** Active employees who had already joined on that date. */
    private int headcount(Employee[] all, LocalDate asOf) {
        int n = 0;
        for (Employee e : all) {
            if (e.isActive() && !e.getJoinDate().isAfter(asOf)) n++;
        }
        return n;
    }

    /** Reviews dated after 'from' and up to 'to'. */
    private int reviewsBetween(Review[] reviews, LocalDate from, LocalDate to) {
        int n = 0;
        for (Review r : reviews) {
            if (r.getReviewDate().isAfter(from) && !r.getReviewDate().isAfter(to)) n++;
        }
        return n;
    }

    private int promotionsBetween(PromotionRecord[] promotions, LocalDate from, LocalDate to) {
        int n = 0;
        for (PromotionRecord p : promotions) {
            if (p.getDate().isAfter(from) && !p.getDate().isAfter(to)) n++;
        }
        return n;
    }

    /** Working days of leave after 'from' and up to 'to'. */
    private int leaveDays(LeaveRecord[] leave, String employeeId, LocalDate from, LocalDate to, boolean unplannedOnly) {
        return leaveDaysInclusive(leave, employeeId, from.plusDays(1), to, unplannedOnly);
    }

    /** Working days of leave between start and end (both inclusive), clipped to that range. */
    private int leaveDaysInclusive(LeaveRecord[] leave, String employeeId, LocalDate start, LocalDate end,
                                   boolean unplannedOnly) {
        int days = 0;
        for (LeaveRecord r : leave) {
            if (employeeId != null && !r.getEmployeeId().equalsIgnoreCase(employeeId)) continue;
            if (unplannedOnly && r.getType().equals(LeaveRecord.ANNUAL)) continue;
            LocalDate s = r.getStartDate().isBefore(start) ? start : r.getStartDate();
            LocalDate e = r.getEndDate().isAfter(end) ? end : r.getEndDate();
            if (!s.isAfter(e)) days += DateUtil.workingDays(s, e);
        }
        return days;
    }

    private double kpi(Review r, int i) {
        switch (i) {
            case 0: return r.getQuality();
            case 1: return r.getDelivery();
            case 2: return r.getTeamwork();
            default: return r.getAttendance();
        }
    }

    // =======================================================================
    // Helpers
    // =======================================================================

    private String checkPeriod(String period) throws InvalidInputException {
        if (period == null || period.isEmpty()) return "month";
        for (String p : PERIODS) {
            if (p.equalsIgnoreCase(period)) return p;
        }
        throw new InvalidInputException("period must be week, month or year (got \"" + period + "\").");
    }

    private LocalDate back(LocalDate date, String period) {
        switch (period) {
            case "week": return date.minusWeeks(1);
            case "year": return date.minusYears(1);
            default: return date.minusMonths(1);
        }
    }

    /** {key, label, unit, higherIsBetter, now, then} for one headline number. */
    private String metric(String key, String label, String unit, boolean higherIsBetter, double now, double then) {
        return "{" + JsonUtil.pair("key", key) + ","
                + JsonUtil.pair("label", label) + ","
                + JsonUtil.pair("unit", unit) + ","
                + JsonUtil.pair("higherIsBetter", higherIsBetter) + ","
                + nowThen(now, then) + "}";
    }

    /** "now":x,"then":y,"change":x-y  (null where there is no data). */
    private String nowThen(double now, double then) {
        double change = Double.isNaN(now) || Double.isNaN(then) ? Double.NaN : now - then;
        return numberOrNull("now", now) + "," + numberOrNull("then", then) + "," + numberOrNull("change", change);
    }

    private String numberOrNull(String key, double value) {
        return Double.isNaN(value) ? JsonUtil.pairRaw(key, "null") : JsonUtil.pair(key, value);
    }

    private Employee find(Employee[] all, String id) {
        for (Employee e : all) {
            if (e.getId().equalsIgnoreCase(id)) return e;
        }
        return null;
    }
}
