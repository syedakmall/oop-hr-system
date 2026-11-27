package backend.model;

import backend.exception.InvalidInputException;
import backend.exception.NotEligibleForPromotionException;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Fixed-term contract staff.
 * Pay = flat monthly rate (no allowance). 12 days annual leave.
 * Must have at least 24 months of service before a promotion.
 */
public class ContractEmployee extends Employee {

    public static final String TYPE = "CONTRACT";

    private LocalDate contractEndDate; // may be null (open-ended)

    public ContractEmployee(String id, String name, String email, String department, String position,
                            int grade, double salary, LocalDate joinDate, LocalDate gradeStartDate,
                            boolean active, LocalDate contractEndDate) {
        super(id, name, email, department, position, grade, salary, joinDate, gradeStartDate, active);
        this.contractEndDate = contractEndDate;
    }

    @Override
    public double calculateMonthlyPay() {
        return salary; // flat monthly rate
    }

    @Override
    public int getAnnualLeaveEntitlement() {
        return 12;
    }

    /**
     * Contract rules: ≥24 months of service, last-2-review average ≥3.5,
     * no promotion in the last 12 months, not already at G5.
     */
    @Override
    public RuleCheck[] checkPromotionEligibility(PromotionContext ctx) throws NotEligibleForPromotionException {
        int service = ctx.getMonthsOfService();
        RuleCheck[] checks = {
            new RuleCheck("At least 24 months of contract service", service >= 24,
                    service >= 24
                        ? service + " months of service"
                        : "Only " + service + " months of contract service, needs 24"),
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
        return "Contract";
    }

    @Override
    protected String getExtraFileValue() {
        return DateUtil.format(contractEndDate);
    }

    @Override
    protected String getExtraJsonFields() {
        return JsonUtil.pair("contractEndDate", DateUtil.format(contractEndDate));
    }

    @Override
    public void setExtraValue(String value) throws InvalidInputException {
        if (value == null || value.trim().isEmpty()) {
            this.contractEndDate = null;
        } else {
            this.contractEndDate = DateUtil.parse(value, "Contract end date");
        }
    }

    public LocalDate getContractEndDate() {
        return contractEndDate;
    }
}
