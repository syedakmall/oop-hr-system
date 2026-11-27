package backend.model;

import backend.exception.InvalidInputException;
import backend.exception.NotEligibleForPromotionException;
import backend.util.CsvUtil;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Abstract parent of every kind of employee.
 *
 * Shared data (id, name, grade, salary, dates ...) lives here.
 * Behaviour that differs per employment type is declared abstract and
 * overridden by FullTimeEmployee, ContractEmployee and Intern (polymorphism):
 *   - calculateMonthlyPay()
 *   - getAnnualLeaveEntitlement()
 *   - checkPromotionEligibility(...)
 *   - getType()
 */
public abstract class Employee {

    /** Minimum average of the last two reviews needed for promotion. */
    public static final double MIN_PROMOTION_AVERAGE = 3.5;
    public static final int TOP_GRADE = 5;

    protected String id;              // e.g. E001
    protected String name;
    protected String email;
    protected String department;      // Engineering, Finance, Marketing, Operations
    protected String position;        // job title
    protected int grade;              // 1..5  (shown as G1..G5)
    protected double salary;          // base salary / monthly contract rate / intern stipend
    protected LocalDate joinDate;
    protected LocalDate gradeStartDate; // when the employee reached the current grade
    protected boolean active;

    public Employee(String id, String name, String email, String department, String position,
                    int grade, double salary, LocalDate joinDate, LocalDate gradeStartDate, boolean active) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.department = department;
        this.position = position;
        this.grade = grade;
        this.salary = salary;
        this.joinDate = joinDate;
        this.gradeStartDate = gradeStartDate;
        this.active = active;
    }

    // ======================================================================
    // Abstract methods – each subclass gives its own version (polymorphism)
    // ======================================================================

    /** Total monthly pay in RM. */
    public abstract double calculateMonthlyPay();

    /** Annual leave days per year. */
    public abstract int getAnnualLeaveEntitlement();

    /**
     * Checks every promotion rule for this type of employee.
     *
     * @return the checklist (all rules passed) if the employee is eligible
     * @throws NotEligibleForPromotionException if any rule fails; the
     *         exception carries the full checklist and a readable reason
     */
    public abstract RuleCheck[] checkPromotionEligibility(PromotionContext ctx)
            throws NotEligibleForPromotionException;

    /** Type code used in files and JSON: FULL_TIME, CONTRACT or INTERN. */
    public abstract String getType();

    /** Human-friendly type name, e.g. "Full-time". */
    public abstract String getTypeLabel();

    /** The one subclass-specific value stored in the last column of employees.txt. */
    protected abstract String getExtraFileValue();

    /** Subclass-specific JSON fields (without surrounding braces). */
    protected abstract String getExtraJsonFields();

    // ======================================================================
    // Shared helpers for the promotion rules (used by the subclasses)
    // ======================================================================

    /** Rule: average of the last 2 reviews must be at least 3.5. */
    protected RuleCheck lastTwoReviewsRule(PromotionContext ctx) {
        String name = "Average of last 2 reviews ≥ " + MIN_PROMOTION_AVERAGE;
        if (ctx.getReviewCount() < 2) {
            return new RuleCheck(name, false,
                    "Only " + ctx.getReviewCount() + " review(s) on record, needs at least 2");
        }
        boolean ok = ctx.getAverageOfLastTwo() >= MIN_PROMOTION_AVERAGE;
        String avg = JsonUtil.number(ctx.getAverageOfLastTwo());
        return new RuleCheck(name, ok, ok
                ? "Average of last 2 reviews is " + avg
                : "Average of last 2 reviews is " + avg + ", needs " + MIN_PROMOTION_AVERAGE);
    }

    /** Rule: no promotion in the last 12 months. */
    protected RuleCheck noRecentPromotionRule(PromotionContext ctx) {
        String name = "No promotion in the last 12 months";
        int months = ctx.getMonthsSinceLastPromotion();
        if (months < 0) {
            return new RuleCheck(name, true, "No previous promotion on record");
        }
        boolean ok = months >= 12;
        return new RuleCheck(name, ok, ok
                ? "Last promoted " + months + " months ago"
                : "Promoted only " + months + " months ago, must wait 12 months");
    }

    /** Rule: cannot be promoted beyond G5. */
    protected RuleCheck notAtTopGradeRule() {
        boolean ok = grade < TOP_GRADE;
        return new RuleCheck("Not already at G" + TOP_GRADE, ok, ok
                ? "Currently G" + grade + ", next grade is G" + (grade + 1)
                : "Already at the highest grade (G" + TOP_GRADE + ")");
    }

    /**
     * If any rule failed, throws NotEligibleForPromotionException with all
     * the failed reasons joined together. Otherwise does nothing.
     */
    protected void throwIfAnyRuleFailed(RuleCheck[] checks) throws NotEligibleForPromotionException {
        String reasons = "";
        for (RuleCheck check : checks) {
            if (!check.isPassed()) {
                reasons += (reasons.isEmpty() ? "" : "; ") + check.getDetail();
            }
        }
        if (!reasons.isEmpty()) {
            throw new NotEligibleForPromotionException(
                    id + " is not eligible for promotion: " + reasons + ".", checks);
        }
    }

    // ======================================================================
    // File and JSON conversion
    // ======================================================================

    /**
     * One line of employees.txt:
     * type,id,name,email,department,position,grade,salary,joinDate,gradeStartDate,active,extra
     */
    public String toFileLine() {
        return getType() + "," + id + "," + CsvUtil.escape(name) + "," + CsvUtil.escape(email) + ","
                + CsvUtil.escape(department) + "," + CsvUtil.escape(position) + "," + grade + ","
                + salary + "," + DateUtil.format(joinDate) + "," + DateUtil.format(gradeStartDate) + ","
                + active + "," + CsvUtil.escape(getExtraFileValue());
    }

    /**
     * Factory method: reads one line of employees.txt and creates the right
     * subclass based on the first column (the type).
     */
    public static Employee fromFileLine(String line) {
        String[] f = CsvUtil.split(line);
        String type = f[0];
        String id = f[1];
        String name = CsvUtil.unescape(f[2]);
        String email = CsvUtil.unescape(f[3]);
        String dept = CsvUtil.unescape(f[4]);
        String position = CsvUtil.unescape(f[5]);
        int grade = Integer.parseInt(f[6]);
        double salary = Double.parseDouble(f[7]);
        LocalDate joined = DateUtil.parseOrNull(f[8]);
        LocalDate gradeStart = DateUtil.parseOrNull(f[9]);
        boolean active = Boolean.parseBoolean(f[10]);
        String extra = f.length > 11 ? CsvUtil.unescape(f[11]) : "";

        switch (type) {
            case FullTimeEmployee.TYPE:
                double allowance = extra.isEmpty() ? 0 : Double.parseDouble(extra);
                return new FullTimeEmployee(id, name, email, dept, position, grade, salary,
                        joined, gradeStart, active, allowance);
            case ContractEmployee.TYPE:
                return new ContractEmployee(id, name, email, dept, position, grade, salary,
                        joined, gradeStart, active, DateUtil.parseOrNull(extra));
            case Intern.TYPE:
                return new Intern(id, name, email, dept, position, grade, salary,
                        joined, gradeStart, active, extra);
            default:
                throw new IllegalArgumentException("Unknown employee type: " + type);
        }
    }

    /** JSON sent to the frontend. Uses the polymorphic methods for pay and leave. */
    public String toJson() {
        return "{"
                + JsonUtil.pair("id", id) + ","
                + JsonUtil.pair("type", getType()) + ","
                + JsonUtil.pair("typeLabel", getTypeLabel()) + ","
                + JsonUtil.pair("name", name) + ","
                + JsonUtil.pair("email", email) + ","
                + JsonUtil.pair("department", department) + ","
                + JsonUtil.pair("position", position) + ","
                + JsonUtil.pair("grade", grade) + ","
                + JsonUtil.pair("gradeCode", "G" + grade) + ","
                + JsonUtil.pair("salary", salary) + ","
                + JsonUtil.pair("monthlyPay", calculateMonthlyPay()) + ","
                + JsonUtil.pair("annualLeaveEntitlement", getAnnualLeaveEntitlement()) + ","
                + JsonUtil.pair("joinDate", DateUtil.format(joinDate)) + ","
                + JsonUtil.pair("gradeStartDate", DateUtil.format(gradeStartDate)) + ","
                + JsonUtil.pair("active", active) + ","
                + getExtraJsonFields()
                + "}";
    }

    // ======================================================================
    // Getters and setters
    // ======================================================================

    public String getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getDepartment() { return department; }
    public String getPosition() { return position; }
    public int getGrade() { return grade; }
    public double getSalary() { return salary; }
    public LocalDate getJoinDate() { return joinDate; }
    public LocalDate getGradeStartDate() { return gradeStartDate; }
    public boolean isActive() { return active; }

    public void setName(String name) { this.name = name; }
    public void setEmail(String email) { this.email = email; }
    public void setDepartment(String department) { this.department = department; }
    public void setPosition(String position) { this.position = position; }
    public void setGrade(int grade) { this.grade = grade; }
    public void setSalary(double salary) { this.salary = salary; }
    public void setGradeStartDate(LocalDate date) { this.gradeStartDate = date; }
    public void setActive(boolean active) { this.active = active; }

    /** Sets the subclass-specific value (allowance / contract end / university) from text. */
    public abstract void setExtraValue(String value) throws InvalidInputException;
}
