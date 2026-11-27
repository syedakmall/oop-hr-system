package backend.model;

import backend.exception.InvalidInputException;
import backend.exception.NotEligibleForPromotionException;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Permanent full-time staff.
 * Pay = base salary + fixed monthly allowance. 16 days annual leave.
 * Follows the standard promotion rules.
 */
public class FullTimeEmployee extends Employee {

    public static final String TYPE = "FULL_TIME";
    public static final double DEFAULT_ALLOWANCE = 300.0; // used when an intern is converted

    private double allowance; // fixed monthly allowance in RM

    public FullTimeEmployee(String id, String name, String email, String department, String position,
                            int grade, double salary, LocalDate joinDate, LocalDate gradeStartDate,
                            boolean active, double allowance) {
        super(id, name, email, department, position, grade, salary, joinDate, gradeStartDate, active);
        this.allowance = allowance;
    }

    @Override
    public double calculateMonthlyPay() {
        return salary + allowance;
    }

    @Override
    public int getAnnualLeaveEntitlement() {
        return 16;
    }

    /**
     * Standard rules: ≥12 months at current grade, last-2-review average ≥3.5,
     * no promotion in the last 12 months, not already at G5.
     * (The new-salary-in-band rule is checked by PromotionService when promoting.)
     */
    @Override
    public RuleCheck[] checkPromotionEligibility(PromotionContext ctx) throws NotEligibleForPromotionException {
        int monthsAtGrade = ctx.getMonthsAtGrade();
        RuleCheck[] checks = {
            new RuleCheck("At least 12 months at current grade", monthsAtGrade >= 12,
                    monthsAtGrade >= 12
                        ? monthsAtGrade + " months at G" + grade
                        : "Only " + monthsAtGrade + " months at G" + grade + ", needs 12"),
            lastTwoReviewsRule(ctx),
            noRecentPromotionRule(ctx),
            notAtTopGradeRule()
        };
        throwIfAnyRuleFailed(checks);
        return checks;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTypeLabel() {
        return "Full-time";
    }

    @Override
    protected String getExtraFileValue() {
        return Double.toString(allowance);
    }

    @Override
    protected String getExtraJsonFields() {
        return JsonUtil.pair("allowance", allowance);
    }

    @Override
    public void setExtraValue(String value) throws InvalidInputException {
        try {
            double a = Double.parseDouble(value.trim());
            if (a < 0) {
                throw new InvalidInputException("Allowance cannot be negative.");
            }
            this.allowance = a;
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Allowance must be a number.");
        }
    }

    public double getAllowance() {
        return allowance;
    }
}
