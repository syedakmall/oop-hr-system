package backend;

import backend.HrException.InvalidInputException;
import backend.HrException.NotEligibleForPromotionException;
import java.time.LocalDate;

// Full-time staff: salary + allowance, 16 leave days
public class FullTimeEmployee extends Employee {
    public static final String TYPE = "FULL_TIME";
    public static final double DEFAULT_ALLOWANCE = 300.0; // given to an intern who is converted

    private double allowance;

    public FullTimeEmployee(String id, String name, String email, String department, String position, int grade,
                            double salary, LocalDate joinDate, LocalDate gradeStartDate, boolean active, double allowance) {
        super(id, name, email, department, position, grade, salary, joinDate, gradeStartDate, active);
        this.allowance = allowance;
    }

    public double getAllowance() {
        return allowance;
    }

    @Override
    public double calculateMonthlyPay() {
        return salary + allowance;
    }

    @Override
    public int getAnnualLeaveEntitlement() {
        return 16;
    }

    @Override
    public Rule[] checkPromotionEligibility(Facts f) throws NotEligibleForPromotionException {
        int months = f.monthsAtGrade();
        Rule[] checks = {
            new Rule("At least 12 months at current grade", months >= 12, months >= 12
                    ? months + " months at G" + grade
                    : "Only " + months + " months at G" + grade + ", needs 12"),
            lastTwoReviewsRule(f),
            noRecentPromotionRule(f),
            notAtTopGradeRule()
        };
        throwIfAnyRuleFailed(checks);
        return checks;
    }

    @Override
    public String getNextCareerStep() {
        return grade < TOP_GRADE ? "Promotion to G" + (grade + 1) : "Top grade (G" + TOP_GRADE + ") reached";
    }

    @Override
    public Gap[] findPromotionGaps(Facts f) {
        if (topGradeGap() != null) return new Gap[] { topGradeGap() };
        return withoutNulls(waitGap("Time at grade", f.monthsAtGrade(), 12, "at G" + grade),
                lastTwoReviewsGap(f), recentPromotionGap(f));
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
    protected String getExtraValue() {
        return Double.toString(allowance);
    }

    @Override
    public void setExtraValue(String value) throws InvalidInputException {
        double a;
        try {
            a = Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Allowance must be a number.");
        }
        if (!Double.isFinite(a)) throw new InvalidInputException("Allowance must be a finite number.");
        if (a < 0) throw new InvalidInputException("Allowance cannot be negative.");
        allowance = a;
    }

    @Override
    protected Object[] extraJson() {
        return new Object[] { "allowance", allowance };
    }
}
