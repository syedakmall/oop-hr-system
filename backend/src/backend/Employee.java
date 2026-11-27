package backend;

import backend.HrException.InvalidInputException;
import backend.HrException.NotEligibleForPromotionException;
import java.time.LocalDate;

// Abstract parent class. Each subclass overrides pay, leave and promotion rules.
public abstract class Employee {
    public static final double MIN_PROMOTION_AVERAGE = 3.5;
    public static final int TOP_GRADE = 5;

    // Result of one promotion rule
    public record Rule(String name, boolean passed, String detail) {
        public String toJson() {
            return Json.obj("rule", name, "passed", passed, "detail", detail);
        }
    }

    // Something still missing for the next step (used by the coach)
    public record Gap(String area, String detail, String action, int monthsToWait, boolean canClose) {
        public String toJson() {
            return Json.obj("area", area, "detail", detail, "action", action, "monthsToWait", monthsToWait, "canClose", canClose);
        }
    }

    // The numbers the promotion rules need, worked out by Promotions.facts().
    public record Facts(int monthsOfService, int monthsAtGrade, int reviewCount, double averageOfLastTwo,
                        double averageOfAll, int monthsSinceLastPromotion, double latestScore) {}

    protected String id;            // e.g. E001
    protected String name;
    protected String email;
    protected String department;    // Engineering, Finance, Marketing or Operations
    protected String position;      // job title
    protected int grade;            // 1 to 5, shown as G1 to G5
    protected double salary;        // base salary, monthly contract rate or intern stipend
    protected LocalDate joinDate;
    protected LocalDate gradeStartDate;
    protected boolean active;

    public Employee(String id, String name, String email, String department, String position, int grade,
                    double salary, LocalDate joinDate, LocalDate gradeStartDate, boolean active) {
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

    // ---- different for each type of employee ----

    // Total monthly pay in RM.
    public abstract double calculateMonthlyPay();

    // Annual leave days per year.
    public abstract int getAnnualLeaveEntitlement();

    // Returns the checklist, or throws if any rule fails
    public abstract Rule[] checkPromotionEligibility(Facts facts) throws NotEligibleForPromotionException;

    // e.g. "Promotion to G3"
    public abstract String getNextCareerStep();

    // Everything still missing for the next step. Empty when every rule is met.
    public abstract Gap[] findPromotionGaps(Facts facts);

    // FULL_TIME, CONTRACT or INTERN (used in files and JSON).
    public abstract String getType();

    // e.g. "Full-time"
    public abstract String getTypeLabel();

    // Extra field: allowance, contract end date or university
    protected abstract String getExtraValue();

    // Checks and sets the type's extra field from text.
    public abstract void setExtraValue(String value) throws InvalidInputException;

    // The type's extra field as a JSON key and value.
    protected abstract Object[] extraJson();

    // ---- promotion rules shared by the subclasses ----

    protected Rule lastTwoReviewsRule(Facts f) {
        String rule = "Average of last 2 reviews ≥ " + MIN_PROMOTION_AVERAGE;
        if (f.reviewCount() < 2) {
            return new Rule(rule, false, "Only " + f.reviewCount() + " review(s) on record, needs at least 2");
        }
        boolean ok = f.averageOfLastTwo() >= MIN_PROMOTION_AVERAGE;
        String avg = Json.number(f.averageOfLastTwo());
        return new Rule(rule, ok, "Average of last 2 reviews is " + avg + (ok ? "" : ", needs " + MIN_PROMOTION_AVERAGE));
    }

    protected Rule noRecentPromotionRule(Facts f) {
        String rule = "No promotion in the last 12 months";
        int months = f.monthsSinceLastPromotion();
        if (months < 0) return new Rule(rule, true, "No previous promotion on record");
        boolean ok = months >= 12;
        return new Rule(rule, ok, ok ? "Last promoted " + months + " months ago"
                : "Promoted only " + months + " months ago, must wait 12 months");
    }

    protected Rule notAtTopGradeRule() {
        boolean ok = grade < TOP_GRADE;
        return new Rule("Not already at G" + TOP_GRADE, ok, ok
                ? "Currently G" + grade + ", next grade is G" + (grade + 1)
                : "Already at the highest grade (G" + TOP_GRADE + ")");
    }

    // Throws if any rule failed
    protected void throwIfAnyRuleFailed(Rule[] checks) throws NotEligibleForPromotionException {
        String reasons = "";
        for (Rule check : checks) {
            if (!check.passed()) reasons += (reasons.isEmpty() ? "" : "; ") + check.detail();
        }
        if (!reasons.isEmpty()) {
            throw new NotEligibleForPromotionException(id + " is not eligible for promotion: " + reasons + ".", checks);
        }
    }

    // ---- promotion gaps shared by the subclasses ----

    // Gap for a "wait N months" rule, or null when it is already met.
    protected Gap waitGap(String area, int months, int needed, String what) {
        if (months >= needed) return null;
        int left = needed - months;
        return new Gap(area, months + " of " + needed + " months " + what,
                "Keep going: " + left + " more month" + (left == 1 ? "" : "s") + " " + what, left, true);
    }

    // Gap for the "last 2 reviews average ≥ 3.5" rule, or null when it is met.
    protected Gap lastTwoReviewsGap(Facts f) {
        String area = "Review scores";
        if (f.reviewCount() >= 2 && f.averageOfLastTwo() >= MIN_PROMOTION_AVERAGE) return null;
        if (f.reviewCount() == 0) {
            return new Gap(area, "No reviews on record yet",
                    "Complete your next two quarterly reviews with an overall score of 3.5 or more", 0, true);
        }
        double needed = 2 * MIN_PROMOTION_AVERAGE - f.latestScore(); // (latest + next) / 2 must reach 3.5
        String detail = f.reviewCount() == 1 ? "Only 1 review on record, the rule needs 2"
                : "Last 2 reviews average " + Json.number(f.averageOfLastTwo()) + ", needs " + MIN_PROMOTION_AVERAGE;
        String action = needed > 5 ? "Aim for two reviews in a row with an overall score of 3.5 or more"
                : "Score at least " + Json.number(Math.max(1, needed)) + " overall in your next review";
        return new Gap(area, detail, action, 0, true);
    }

    // Gap for "no promotion in 12 months", or null
    protected Gap recentPromotionGap(Facts f) {
        int months = f.monthsSinceLastPromotion();
        if (months < 0 || months >= 12) return null;
        int left = 12 - months;
        return new Gap("Time since last promotion", "Promoted " + months + " months ago",
                "Settle into the new grade: " + left + " more month" + (left == 1 ? "" : "s") + " before the next promotion",
                left, true);
    }

    // Gap when there is no higher grade, or null.
    protected Gap topGradeGap() {
        if (grade < TOP_GRADE) return null;
        return new Gap("Grade", "Already at G" + TOP_GRADE + ", the highest grade",
                "Grow through mentoring, leading projects and sharing expertise", 0, false);
    }

    // Keeps only the gaps that are not null.
    protected static Gap[] withoutNulls(Gap... gaps) {
        int count = 0;
        for (Gap g : gaps) if (g != null) count++;
        Gap[] result = new Gap[count];
        int n = 0;
        for (Gap g : gaps) if (g != null) result[n++] = g;
        return result;
    }

    // ---- files and JSON ----

    // type,id,name,email,department,position,grade,salary,joinDate,gradeStartDate,active,extra
    public String toLine() {
        return getType() + "," + id + "," + Data.esc(name) + "," + Data.esc(email) + "," + Data.esc(department) + ","
                + Data.esc(position) + "," + grade + "," + salary + "," + Data.text(joinDate) + ","
                + Data.text(gradeStartDate) + "," + active + "," + Data.esc(getExtraValue());
    }

    // Reads one line and creates the right subclass
    public static Employee fromLine(String line) {
        String[] f = line.split(",", -1);
        String id = f[1], name = Data.unesc(f[2]), email = Data.unesc(f[3]);
        String dept = Data.unesc(f[4]), position = Data.unesc(f[5]);
        int grade = Integer.parseInt(f[6]);
        double salary = Double.parseDouble(f[7]);
        LocalDate joined = Data.date(f[8]), gradeStart = Data.date(f[9]);
        boolean active = Boolean.parseBoolean(f[10]);
        String extra = f.length > 11 ? Data.unesc(f[11]) : "";
        return switch (f[0]) {
            case FullTimeEmployee.TYPE -> new FullTimeEmployee(id, name, email, dept, position, grade, salary,
                    joined, gradeStart, active, extra.isEmpty() ? 0 : Double.parseDouble(extra));
            case ContractEmployee.TYPE -> new ContractEmployee(id, name, email, dept, position, grade, salary,
                    joined, gradeStart, active, Data.date(extra));
            case Intern.TYPE -> new Intern(id, name, email, dept, position, grade, salary, joined, gradeStart, active, extra);
            default -> throw new IllegalArgumentException("Unknown employee type: " + f[0]);
        };
    }

    // JSON for the website. Pay and leave come from the subclass.
    public String toJson() {
        Object[] extra = extraJson();
        return Json.obj("id", id, "type", getType(), "typeLabel", getTypeLabel(), "name", name, "email", email,
                "department", department, "position", position, "grade", grade, "gradeCode", "G" + grade,
                "salary", salary, "monthlyPay", calculateMonthlyPay(), "annualLeaveEntitlement", getAnnualLeaveEntitlement(),
                "joinDate", Data.text(joinDate), "gradeStartDate", Data.text(gradeStartDate), "active", active,
                extra[0], extra[1]);
    }

    // ---- getters and setters ----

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
}
