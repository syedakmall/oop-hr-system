package backend.service;

import backend.model.Employee;
import backend.model.Intern;
import backend.model.ReadinessResult;
import backend.model.Review;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Calculates a deterministic 0–100 promotion readiness score.
 * The same inputs always give the same score (no AI involved).
 *
 *   Review average      50 pts  – average overall score of the last (up to) 4 reviews
 *   Score trend         20 pts  – latest score compared with the oldest of those reviews
 *   Tenure              15 pts  – months at current grade (months of service for interns), capped at 24
 *   Attendance & leave  15 pts  – attendance KPI (10) + unplanned leave in the last 12 months (5)
 */
public class ReadinessCalculator {

    public static final int RECENT_REVIEWS = 4;

    /**
     * @param reviews all reviews of the employee, oldest first
     * @param unplannedLeaveDays medical + emergency days in the last 12 months
     */
    public ReadinessResult calculate(Employee employee, Review[] reviews, int unplannedLeaveDays, LocalDate today) {
        ReadinessResult result = new ReadinessResult();

        // Take the most recent reviews (at most 4)
        int n = Math.min(RECENT_REVIEWS, reviews.length);
        Review[] recent = new Review[n];
        for (int i = 0; i < n; i++) {
            recent[i] = reviews[reviews.length - n + i];
        }

        // 1) Review average (50) --------------------------------------------
        if (n == 0) {
            result.addComponent("Review average", 0, 50, "No reviews yet");
        } else {
            double sum = 0;
            for (Review r : recent) {
                sum += r.getOverall();
            }
            double avg = sum / n;
            result.addComponent("Review average", scale(avg, 50), 50,
                    "Average " + JsonUtil.number(avg) + "/5 over the last " + n + " review(s)");
        }

        // 2) Score trend (20) – neutral 10 points, +/-10 for a 1-point rise/fall
        if (n < 2) {
            result.addComponent("Score trend", n == 0 ? 0 : 10, 20,
                    n == 0 ? "No reviews yet" : "Only one review, so the trend is treated as neutral");
        } else {
            double change = recent[n - 1].getOverall() - recent[0].getOverall();
            double clamped = Math.max(-1, Math.min(1, change));
            String direction = change > 0 ? "Improving" : (change < 0 ? "Declining" : "Stable");
            result.addComponent("Score trend", 10 + clamped * 10, 20,
                    direction + " (" + (change >= 0 ? "+" : "") + JsonUtil.number(change) + " from "
                    + recent[0].getPeriod() + " to " + recent[n - 1].getPeriod() + ")");
        }

        // 3) Tenure (15) -------------------------------------------------------
        boolean intern = employee instanceof Intern;
        LocalDate since = intern ? employee.getJoinDate() : employee.getGradeStartDate();
        int months = Math.max(0, DateUtil.monthsBetween(since, today));
        result.addComponent("Tenure", Math.min(months, 24) / 24.0 * 15, 15,
                months + " month(s) " + (intern ? "of internship" : "at G" + employee.getGrade())
                + " (full marks at 24)");

        // 4) Attendance KPI (10) + unplanned leave (5) ---------------------------
        double attendancePoints = 0;
        String attendanceText = "no attendance scores yet";
        if (n > 0) {
            double sum = 0;
            for (Review r : recent) {
                sum += r.getAttendance();
            }
            double avgAttendance = sum / n;
            attendancePoints = scale(avgAttendance, 10);
            attendanceText = "attendance KPI " + JsonUtil.number(avgAttendance) + "/5";
        }
        int leavePoints;
        if (unplannedLeaveDays <= 2) leavePoints = 5;
        else if (unplannedLeaveDays <= 5) leavePoints = 3;
        else if (unplannedLeaveDays <= 10) leavePoints = 1;
        else leavePoints = 0;
        result.addComponent("Attendance & leave", attendancePoints + leavePoints, 15,
                capitalise(attendanceText) + ", " + unplannedLeaveDays + " unplanned leave day(s) in 12 months");

        return result;
    }

    /** Converts a 1–5 score to 0..maxPoints (1 -> 0, 5 -> max). */
    private double scale(double score, int maxPoints) {
        return Math.max(0, (score - 1) / 4.0 * maxPoints);
    }

    private String capitalise(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
