package backend.model;

import backend.util.JsonUtil;

/**
 * Everything PromotionService works out about one employee:
 * the rule checklist, whether they are eligible, the readiness score,
 * the review history and which grade they would move to.
 * Used by the "check" endpoint, the dashboard and the AI service.
 */
public class PromotionAssessment {

    private final Employee employee;
    private final RuleCheck[] checks;
    private final boolean eligible;
    private final String reason;            // why not eligible ("" if eligible)
    private final ReadinessResult readiness;
    private final Review[] reviews;         // oldest first
    private final LeaveBalance leaveBalance;
    private final int unplannedLeaveDays;
    private final PromotionContext context;
    private final Grade currentGrade;
    private final Grade targetGrade;        // null when already at G5
    private final boolean conversion;       // true for intern -> full-time

    public PromotionAssessment(Employee employee, RuleCheck[] checks, boolean eligible, String reason,
                               ReadinessResult readiness, Review[] reviews, LeaveBalance leaveBalance,
                               int unplannedLeaveDays, PromotionContext context, Grade currentGrade,
                               Grade targetGrade, boolean conversion) {
        this.employee = employee;
        this.checks = checks;
        this.eligible = eligible;
        this.reason = reason;
        this.readiness = readiness;
        this.reviews = reviews;
        this.leaveBalance = leaveBalance;
        this.unplannedLeaveDays = unplannedLeaveDays;
        this.context = context;
        this.currentGrade = currentGrade;
        this.targetGrade = targetGrade;
        this.conversion = conversion;
    }

    public Employee getEmployee() { return employee; }
    public RuleCheck[] getChecks() { return checks; }
    public boolean isEligible() { return eligible; }
    public String getReason() { return reason; }
    public ReadinessResult getReadiness() { return readiness; }
    public Review[] getReviews() { return reviews; }
    public LeaveBalance getLeaveBalance() { return leaveBalance; }
    public int getUnplannedLeaveDays() { return unplannedLeaveDays; }
    public PromotionContext getContext() { return context; }
    public Grade getCurrentGrade() { return currentGrade; }
    public Grade getTargetGrade() { return targetGrade; }
    public boolean isConversion() { return conversion; }

    /** A sensible starting salary for the promotion: 10% raise, kept inside the new band. */
    public double getSuggestedSalary() {
        if (targetGrade == null) {
            return 0;
        }
        double suggestion = conversion ? targetGrade.getMinSalary() : employee.getSalary() * 1.10;
        suggestion = Math.max(targetGrade.getMinSalary(), Math.min(targetGrade.getMaxSalary(), suggestion));
        return Math.round(suggestion / 50.0) * 50.0; // round to nearest RM 50
    }

    public String toJson() {
        return "{"
                + JsonUtil.pairRaw("employee", employee.toJson()) + ","
                + JsonUtil.pair("eligible", eligible) + ","
                + JsonUtil.pair("reason", reason) + ","
                + JsonUtil.pair("promotionType", conversion ? "Conversion to full-time" : "Grade promotion") + ","
                + JsonUtil.pairRaw("checks", RuleCheck.toJsonArray(checks)) + ","
                + JsonUtil.pairRaw("readiness", readiness.toJson()) + ","
                + JsonUtil.pairRaw("currentGrade", currentGrade == null ? null : currentGrade.toJson()) + ","
                + JsonUtil.pairRaw("targetGrade", targetGrade == null ? null : targetGrade.toJson()) + ","
                + JsonUtil.pair("suggestedSalary", getSuggestedSalary())
                + "}";
    }
}
