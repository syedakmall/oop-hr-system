package backend.model;

import backend.exception.NotEligibleForPromotionException;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Interns from local universities.
 * Pay = monthly stipend. 8 days annual leave.
 * Interns are not promoted up the grades – they can only be "converted"
 * to a full-time G1 employee, which needs ≥3 months of service and an
 * average review score of at least 3.5.
 */
public class Intern extends Employee {

    public static final String TYPE = "INTERN";

    private String university;

    public Intern(String id, String name, String email, String department, String position,
                  int grade, double stipend, LocalDate joinDate, LocalDate gradeStartDate,
                  boolean active, String university) {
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

    /** Conversion rules: ≥3 months of service and average review score ≥3.5. */
    @Override
    public RuleCheck[] checkPromotionEligibility(PromotionContext ctx) throws NotEligibleForPromotionException {
        int service = ctx.getMonthsOfService();
        RuleCheck serviceRule = new RuleCheck("At least 3 months of internship", service >= 3,
                service >= 3
                    ? service + " months of internship"
                    : "Only " + service + " month(s) of internship, needs 3");

        RuleCheck scoreRule;
        String scoreName = "Average review score ≥ " + MIN_PROMOTION_AVERAGE;
        if (ctx.getReviewCount() == 0) {
            scoreRule = new RuleCheck(scoreName, false, "No reviews on record yet");
        } else {
            boolean ok = ctx.getAverageOfAll() >= MIN_PROMOTION_AVERAGE;
            String avg = JsonUtil.number(ctx.getAverageOfAll());
            scoreRule = new RuleCheck(scoreName, ok, ok
                    ? "Average review score is " + avg
                    : "Average review score is " + avg + ", needs " + MIN_PROMOTION_AVERAGE);
        }

        RuleCheck[] checks = { serviceRule, scoreRule };
        throwIfAnyRuleFailed(checks);
        return checks;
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
    protected String getExtraFileValue() {
        return university;
    }

    @Override
    protected String getExtraJsonFields() {
        return JsonUtil.pair("university", university);
    }

    @Override
    public void setExtraValue(String value) {
        this.university = value == null ? "" : value.trim();
    }

    public String getUniversity() {
        return university;
    }
}
