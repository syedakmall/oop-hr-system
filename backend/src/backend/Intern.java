package backend;

import backend.HrException.NotEligibleForPromotionException;
import java.time.LocalDate;

// Intern: stipend, 8 leave days, converts to full-time G1
public class Intern extends Employee {
    public static final String TYPE = "INTERN";

    private String university;

    public Intern(String id, String name, String email, String department, String position, int grade,
                  double stipend, LocalDate joinDate, LocalDate gradeStartDate, boolean active, String university) {
        super(id, name, email, department, position, grade, stipend, joinDate, gradeStartDate, active);
        this.university = university;
    }

    @Override
    public double calculateMonthlyPay() {
        return salary; // the stipend
    }

    @Override
    public int getAnnualLeaveEntitlement() {
        return 8;
    }

    @Override
    public Rule[] checkPromotionEligibility(Facts f) throws NotEligibleForPromotionException {
        int service = f.monthsOfService();
        Rule serviceRule = new Rule("At least 3 months of internship", service >= 3, service >= 3
                ? service + " months of internship"
                : "Only " + service + " month(s) of internship, needs 3");
        String scoreName = "Average review score ≥ " + MIN_PROMOTION_AVERAGE;
        Rule scoreRule;
        if (f.reviewCount() == 0) {
            scoreRule = new Rule(scoreName, false, "No reviews on record yet");
        } else {
            boolean ok = f.averageOfAll() >= MIN_PROMOTION_AVERAGE;
            scoreRule = new Rule(scoreName, ok, "Average review score is " + Json.number(f.averageOfAll())
                    + (ok ? "" : ", needs " + MIN_PROMOTION_AVERAGE));
        }
        Rule[] checks = { serviceRule, scoreRule };
        throwIfAnyRuleFailed(checks);
        return checks;
    }

    @Override
    public String getNextCareerStep() {
        return "Conversion to full-time G1";
    }

    @Override
    public Gap[] findPromotionGaps(Facts f) {
        Gap scoreGap = null;
        int n = f.reviewCount();
        if (n == 0) {
            scoreGap = new Gap("Review scores", "No reviews on record yet",
                    "Complete your first review with an overall score of 3.5 or more", 0, true);
        } else if (f.averageOfAll() < MIN_PROMOTION_AVERAGE) {
            double needed = MIN_PROMOTION_AVERAGE * (n + 1) - f.averageOfAll() * n; // what the next review must score
            scoreGap = new Gap("Review scores",
                    "Average review score " + Json.number(f.averageOfAll()) + ", needs " + MIN_PROMOTION_AVERAGE,
                    needed > 5 ? "Aim for several reviews in a row with an overall score of 4 or more"
                            : "Score at least " + Json.number(needed) + " overall in your next review", 0, true);
        }
        return withoutNulls(waitGap("Internship length", f.monthsOfService(), 3, "of internship"), scoreGap);
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTypeLabel() {
        return "Intern";
    }

    @Override
    protected String getExtraValue() {
        return university;
    }

    @Override
    public void setExtraValue(String value) {
        university = value == null ? "" : value.trim();
    }

    @Override
    protected Object[] extraJson() {
        return new Object[] { "university", university };
    }
}
