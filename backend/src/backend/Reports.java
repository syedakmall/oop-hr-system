package backend;

import backend.HrException.EmployeeNotFoundException;
import java.time.LocalDate;

// HR dashboard and the employee portal pages (own record only)
public class Reports {

    // ---- dashboard (headcounts and averages count ACTIVE employees only) ----

    static String dashboardJson() {
        LocalDate today = LocalDate.now();
        String[] depts = Hr.DEPARTMENTS;
        int[] last = Hr.lastFinishedQuarter(today);
        int year = last[0], quarter = last[1];

        int active = 0, onLeave = 0, reviewsDue = 0, fullTime = 0, contract = 0, interns = 0, scored = 0;
        double scoreSum = 0;
        int[] deptCount = new int[depts.length], deptScored = new int[depts.length];
        double[] deptScoreSum = new double[depts.length];
        String[] eligible = new String[Data.employeeCount];
        int eligibleCount = 0;

        for (Employee e : Data.allEmployees()) {
            if (!e.isActive()) continue;
            active++;
            if (e instanceof FullTimeEmployee) fullTime++;
            else if (e instanceof ContractEmployee) contract++;
            else interns++;

            int d = indexOf(depts, e.getDepartment());
            if (d >= 0) deptCount[d]++;
            Review[] reviews = Data.reviewsOf(e.getId());
            if (reviews.length > 0) { // the latest review counts towards the averages
                double latest = reviews[reviews.length - 1].overall();
                scoreSum += latest;
                scored++;
                if (d >= 0) {
                    deptScoreSum[d] += latest;
                    deptScored[d]++;
                }
            }
            if (!Data.hasReview(e.getId(), year, quarter)) reviewsDue++;
            for (Leave l : Data.leaveOf(e.getId())) {
                if (l.overlaps(today, today)) {
                    onLeave++;
                    break;
                }
            }

            Promotions.Assessment a = Promotions.assess(e);
            if (a.eligible()) {
                eligible[eligibleCount++] = Json.obj("id", e.getId(), "name", e.getName(), "department", e.getDepartment(),
                        "typeLabel", e.getTypeLabel(), "gradeCode", "G" + e.getGrade(),
                        "promotionType", a.conversion() ? "Conversion" : "Promotion",
                        "readinessScore", a.readiness().total());
            }
        }

        String[] headcount = new String[depts.length], averages = new String[depts.length];
        for (int i = 0; i < depts.length; i++) {
            headcount[i] = Json.obj("label", depts[i], "count", deptCount[i]);
            averages[i] = Json.obj("department", depts[i],
                    "average", deptScored[i] == 0 ? 0.0 : deptScoreSum[i] / deptScored[i], "reviewed", deptScored[i]);
        }
        String[] byType = { Json.obj("label", "Full-time", "count", fullTime),
                Json.obj("label", "Contract", "count", contract), Json.obj("label", "Intern", "count", interns) };

        Promotion[] promotions = Data.promotionsOf(null);
        int recentCount = Math.min(5, promotions.length);
        String[] recent = new String[recentCount];
        for (int i = 0; i < recentCount; i++) recent[i] = promotions[i].toJsonWithName();

        String totals = Json.obj("active", active, "inactive", Data.employeeCount - active, "eligible", eligibleCount,
                "onLeaveToday", onLeave, "averageScore", scored == 0 ? 0.0 : scoreSum / scored,
                "reviewsDue", reviewsDue, "reviewPeriod", year + "-Q" + quarter);
        return Json.obj("totals", Json.raw(totals),
                "headcountByType", Json.raw(Json.array(byType, 3)),
                "headcountByDepartment", Json.raw(Json.array(headcount, depts.length)),
                "avgScoreByDepartment", Json.raw(Json.array(averages, depts.length)),
                "eligibleEmployees", Json.raw(Json.array(eligible, eligibleCount)),
                "recentPromotions", Json.raw(Json.array(recent, recentCount)),
                "scoreTrend", Json.raw(scoreTrend(today)),
                "leaveTrend", Json.raw(leaveTrend(today)));
    }

    // Average score of active staff for the last 8 quarters
    private static String scoreTrend(LocalDate today) {
        int last = today.getYear() * 4 + Hr.quarterOf(today) - 2; // last finished quarter, counted since year 0
        String[] items = new String[8];
        for (int k = 0; k < 8; k++) {
            int q = last - (7 - k);
            int year = q / 4, quarter = q % 4 + 1;
            double sum = 0;
            int count = 0;
            for (int i = 0; i < Data.reviewCount; i++) {
                Review r = Data.reviews[i];
                if (r.year() != year || r.quarter() != quarter) continue;
                Employee e = Data.findEmployee(r.employeeId());
                if (e == null || !e.isActive()) continue; // only people still working here
                sum += r.overall();
                count++;
            }
            items[k] = Json.obj("period", year + "-Q" + quarter, "average", count == 0 ? null : sum / count,
                    "reviews", count);
        }
        return Json.array(items, 8);
    }

    // Planned and unplanned leave days for the last 12 months
    private static String leaveTrend(LocalDate today) {
        String[] items = new String[12];
        LocalDate thisMonth = today.withDayOfMonth(1);
        for (int k = 0; k < 12; k++) {
            LocalDate start = thisMonth.minusMonths(11 - k);
            LocalDate end = start.plusMonths(1).minusDays(1);
            if (end.isAfter(today)) end = today;
            int planned = 0, unplanned = 0;
            for (int i = 0; i < Data.leaveCount; i++) {
                Leave l = Data.leave[i];
                // clip the leave to this month, then count its working days
                LocalDate s = l.startDate().isBefore(start) ? start : l.startDate();
                LocalDate e = l.endDate().isAfter(end) ? end : l.endDate();
                if (s.isAfter(e)) continue;
                if (l.type().equals(Leave.ANNUAL)) planned += Hr.workingDays(s, e);
                else unplanned += Hr.workingDays(s, e);
            }
            items[k] = Json.obj("month", start.toString().substring(0, 7), "planned", planned, "unplanned", unplanned,
                    "total", planned + unplanned);
        }
        return Json.array(items, 12);
    }

    private static int indexOf(String[] list, String value) {
        for (int i = 0; i < list.length; i++) {
            if (list[i].equalsIgnoreCase(value)) return i;
        }
        return -1;
    }

    // ---- employee portal (fields picked one by one: no pay or private HR notes) ----

    static String overviewJson(String id) throws EmployeeNotFoundException {
        Employee e = Data.getEmployee(id);
        LocalDate today = LocalDate.now();
        Review[] reviews = Data.reviewsOf(e.getId()); // oldest first
        Leave[] leave = newestFirst(Data.leaveOf(e.getId()));
        String[] history = new String[leave.length];
        for (int i = 0; i < leave.length; i++) {
            Leave l = leave[i];
            history[i] = Json.obj("type", l.type(), "startDate", Data.text(l.startDate()),
                    "endDate", Data.text(l.endDate()), "days", l.days());
        }
        return Json.obj("employeeId", e.getId(), "name", e.getName(), "position", e.getPosition(),
                "email", e.getEmail(), "department", e.getDepartment(), "employeeType", e.getType(),
                "employeeTypeLabel", e.getTypeLabel(),
                "grade", e.getGrade(), "joinDate", Data.text(e.getJoinDate()),
                "tenureMonths", Hr.monthsBetween(e.getJoinDate(), today),
                "leaveBalance", Json.raw(Hr.balanceJson(e, today.getYear())),
                "leaveHistory", Json.raw(Json.array(history, history.length)),
                "reviewTrend", Json.raw(reviewTrend(reviews)),
                "latestReview", Json.raw(reviews.length == 0 ? "null" : reviewJson(reviews[reviews.length - 1])));
    }

    // Leave sorted by start date, newest first.
    private static Leave[] newestFirst(Leave[] list) {
        Leave[] sorted = list.clone();
        for (int i = 1; i < sorted.length; i++) {
            Leave current = sorted[i];
            int j = i - 1;
            while (j >= 0 && sorted[j].startDate().isBefore(current.startDate())) {
                sorted[j + 1] = sorted[j];
                j--;
            }
            sorted[j + 1] = current;
        }
        return sorted;
    }

    // The 8 quarters ending with the latest review
    private static String[] eightQuarters(Review[] oldestFirst) {
        if (oldestFirst.length == 0) return new String[0];
        Review latest = oldestFirst[oldestFirst.length - 1];
        int lastQuarter = latest.year() * 4 + latest.quarter() - 1;
        String[] periods = new String[8];
        for (int i = 0; i < 8; i++) {
            int q = lastQuarter - (7 - i);
            periods[i] = q / 4 + "-Q" + (q % 4 + 1);
        }
        return periods;
    }

    // Overall score for each of the 8 quarters (null when there was no review)
    private static String reviewTrend(Review[] oldestFirst) {
        String[] periods = eightQuarters(oldestFirst);
        String[] points = new String[periods.length];
        for (int i = 0; i < periods.length; i++) {
            String score = null;
            for (Review r : oldestFirst) {
                if (r.period().equals(periods[i])) score = Json.number(r.overall());
            }
            points[i] = Json.obj("period", periods[i], "overall", score == null ? null : Json.raw(score));
        }
        return Json.array(points, points.length);
    }

    static String performanceJson(String id) throws EmployeeNotFoundException {
        Review[] reviews = Data.reviewsOf(Data.getEmployee(id).getId()); // oldest first, ready for charts
        String[] items = new String[reviews.length];
        for (int i = 0; i < reviews.length; i++) items[i] = reviewJson(reviews[i]);
        String[] periods = eightQuarters(reviews);
        return Json.obj("attendanceLabel", "Quarterly attendance review score (1-5)",
                "trendPeriods", Json.raw(Json.strings(periods, periods.length)),
                "reviews", Json.raw(Json.array(items, items.length)));
    }

    private static String reviewJson(Review r) {
        return Json.obj("period", r.period(), "reviewDate", Data.text(r.reviewDate()), "overall", r.overall(),
                "quality", r.quality(), "delivery", r.delivery(), "teamwork", r.teamwork(),
                "quarterlyAttendanceScore", r.attendance());
    }

    static String developmentJson(String id) throws EmployeeNotFoundException {
        Promotions.Assessment a = Promotions.check(id);
        Promotion[] past = Data.promotionsOf(a.employee().getId());
        String[] milestones = new String[past.length];
        for (int i = 0; i < past.length; i++) {
            milestones[i] = Json.obj("date", Data.text(past[i].date()), "fromGrade", past[i].fromGrade(),
                    "toGrade", past[i].toGrade());
        }
        return Json.obj("path", a.conversion() ? "Conversion to full-time" : "Grade promotion",
                "currentGrade", a.employee().getGrade(), "employmentType", a.employee().getTypeLabel(),
                "possibleGrade", a.targetGrade() == null ? null : a.targetGrade().code(),
                "conversion", a.conversion(), "meetsCurrentCriteria", a.eligible(),
                "guidance", "These criteria describe eligibility. HR makes the official promotion decision.",
                "criteria", Json.raw(Hr.rulesJson(a.checks())),
                "milestones", Json.raw(Json.array(milestones, past.length)));
    }
}
