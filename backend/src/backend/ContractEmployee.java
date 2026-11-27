package backend;

import backend.HrException.InvalidInputException;
import backend.HrException.NotEligibleForPromotionException;
import java.time.LocalDate;

// Contract: flat rate, 12 leave days, 24 months of service to promote
public class ContractEmployee extends Employee {
    public static final String TYPE = "CONTRACT";

    private LocalDate contractEndDate; // null means open-ended

    public ContractEmployee(String id, String name, String email, String department, String position, int grade,
                            double salary, LocalDate joinDate, LocalDate gradeStartDate, boolean active,
                            LocalDate contractEndDate) {
        super(id, name, email, department, position, grade, salary, joinDate, gradeStartDate, active);
        this.contractEndDate = contractEndDate;
    }

    public LocalDate getContractEndDate() {
        return contractEndDate;
    }

    @Override
    public double calculateMonthlyPay() {
        return salary;
    }

    @Override
    public int getAnnualLeaveEntitlement() {
        return 12;
    }

    @Override
    public Rule[] checkPromotionEligibility(Facts f) throws NotEligibleForPromotionException {
        int service = f.monthsOfService();
        Rule[] checks = {
            new Rule("At least 24 months of contract service", service >= 24, service >= 24
                    ? service + " months of service"
                    : "Only " + service + " months of contract service, needs 24"),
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
        return withoutNulls(waitGap("Contract service", f.monthsOfService(), 24, "of contract service"),
                lastTwoReviewsGap(f), recentPromotionGap(f));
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
    protected String getExtraValue() {
        return Data.text(contractEndDate);
    }

    @Override
    public void setExtraValue(String value) throws InvalidInputException {
        contractEndDate = value == null || value.isBlank() ? null : Hr.parseDate(value, "Contract end date");
    }

    @Override
    protected Object[] extraJson() {
        return new Object[] { "contractEndDate", Data.text(contractEndDate) };
    }
}
