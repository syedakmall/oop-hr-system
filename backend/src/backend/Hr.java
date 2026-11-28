package backend;

import backend.HrException.DuplicateEmployeeIdException;
import backend.HrException.EmployeeNotFoundException;
import backend.HrException.InsufficientLeaveBalanceException;
import backend.HrException.InvalidInputException;
import backend.HrException.InvalidReviewScoreException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

// Rules for employees, reviews and leave. Every change is saved straight away.
public class Hr {
    public static final String[] DEPARTMENTS = { "Engineering", "Finance", "Marketing", "Operations" };
    public static final String[] TYPES = { FullTimeEmployee.TYPE, ContractEmployee.TYPE, Intern.TYPE };
    public static final double MIN_STIPEND = 500;   // interns are not on the grade bands
    public static final double MAX_STIPEND = 3000;

    // ---- employees ----

    // Employee JSON plus leave balance, latest score and time at grade
    static String employeeJson(Employee e) {
        Review[] reviews = Data.reviewsOf(e.getId());
        LocalDate today = LocalDate.now();
        Review last = reviews.length == 0 ? null : reviews[reviews.length - 1];
        return Json.extend(e.toJson(), "leaveBalance", Json.raw(balanceJson(e, today.getYear())),
                "latestScore", Json.raw(last == null ? "null" : Json.number(last.overall())),
                "latestMeetsTarget", last != null && last.meetsTarget(),
                "reviewCount", reviews.length,
                "monthsAtGrade", Math.max(0, monthsBetween(e.getGradeStartDate(), today)));
    }

    static String employeesJson(boolean withCounts) {
        String[] items = new String[Data.employeeCount];
        int active = 0;
        for (int i = 0; i < Data.employeeCount; i++) {
            items[i] = employeeJson(Data.employees[i]);
            if (Data.employees[i].isActive()) active++;
        }
        String rows = Json.array(items, items.length);
        if (!withCounts) return rows;
        return Json.obj("employees", Json.raw(rows), "active", active, "inactive", Data.employeeCount - active,
                "total", Data.employeeCount);
    }

    static String gradesJson(boolean withStipend) {
        String[] items = new String[Data.gradeCount];
        for (int i = 0; i < Data.gradeCount; i++) items[i] = Data.grades[i].toJson();
        String rows = Json.array(items, items.length);
        if (!withStipend) return rows;
        return Json.obj("grades", Json.raw(rows), "minStipend", MIN_STIPEND, "maxStipend", MAX_STIPEND);
    }

    // Adds an employee. A blank ID means "use the next free one".
    static Employee createEmployee(String id, String type, String name, String email, String department,
                                   String position, int grade, double salary, String joinDateText, String extra)
            throws HrException {
        if (id == null || id.trim().isEmpty()) {
            id = Data.nextEmployeeId();
        } else {
            id = id.trim().toUpperCase();
            if (!id.matches("E\\d{3,}")) {
                throw new InvalidInputException("Employee ID must look like E001 (letter E followed by 3 digits).");
            }
            if (Data.findEmployee(id) != null) {
                throw new DuplicateEmployeeIdException("Employee ID " + id + " is already in use.");
            }
        }
        type = oneOf(type, TYPES, "Employee type");
        name = requireText(name, "Name");
        email = checkEmail(email);
        department = oneOf(department, DEPARTMENTS, "Department");
        position = requireText(position, "Position");
        LocalDate joined = parseDate(joinDateText, "Join date");
        if (joined.isAfter(LocalDate.now())) throw new InvalidInputException("Join date cannot be in the future.");
        if (type.equals(Intern.TYPE)) grade = 1; // interns stay at G1 until they are converted
        checkSalary(type, grade, salary);

        Employee e = switch (type) {
            case FullTimeEmployee.TYPE -> new FullTimeEmployee(id, name, email, department, position, grade, salary,
                    joined, joined, true, 0);
            case ContractEmployee.TYPE -> new ContractEmployee(id, name, email, department, position, grade, salary,
                    joined, joined, true, null);
            default -> new Intern(id, name, email, department, position, grade, salary, joined, joined, true, "");
        };
        if (extra != null && !extra.trim().isEmpty()) e.setExtraValue(extra); // allowance / contract end / university
        Data.add(e);
        Data.saveEmployees();
        return e;
    }

    // Edits an employee. A null value keeps the old one.
    static Employee updateEmployee(String id, String name, String email, String department, String position,
                                   double salary, String extra) throws HrException {
        Employee e = Data.getEmployee(id);
        if (name != null) name = requireText(name, "Name");
        if (email != null) email = checkEmail(email);
        if (department != null) department = oneOf(department, DEPARTMENTS, "Department");
        if (position != null) position = requireText(position, "Position");
        if (!Double.isNaN(salary)) checkSalary(e.getType(), e.getGrade(), salary);

        // check everything first, then change
        if (extra != null) e.setExtraValue(extra);
        if (name != null) e.setName(name);
        if (email != null) e.setEmail(email);
        if (department != null) e.setDepartment(department);
        if (position != null) e.setPosition(position);
        if (!Double.isNaN(salary)) e.setSalary(salary);
        Data.saveEmployees();
        return e;
    }

    // Deactivates or re-activates an employee
    static Employee setActive(String id, boolean active) throws HrException {
        Employee e = Data.getEmployee(id);
        if (e.isActive() == active) {
            throw new InvalidInputException(id + " is already " + (active ? "active" : "deactivated") + ".");
        }
        e.setActive(active);
        Data.saveEmployees();
        return e;
    }

    // Reviews, leave and promotions are only allowed for active employees.
    static void requireActive(Employee e) throws InvalidInputException {
        if (!e.isActive()) {
            throw new InvalidInputException(e.getId() + " (" + e.getName()
                    + ") is deactivated: reviews, leave and promotions are not allowed.");
        }
    }

    private static String checkEmail(String email) throws InvalidInputException {
        email = requireText(email, "Email");
        if (!email.contains("@") || !email.contains(".")) {
            throw new InvalidInputException("Email '" + email + "' does not look valid.");
        }
        return email;
    }

    // Salary must fit the grade band (interns: stipend range)
    private static void checkSalary(String type, int level, double salary) throws InvalidInputException {
        boolean intern = type.equals(Intern.TYPE);
        requirePositive(salary, intern ? "Stipend" : "Salary");
        if (intern) {
            if (salary < MIN_STIPEND || salary > MAX_STIPEND) {
                throw new InvalidInputException("Intern stipend must be between RM " + Json.number(MIN_STIPEND)
                        + " and RM " + Json.number(MAX_STIPEND) + ".");
            }
            return;
        }
        Grade grade = Data.grade(level);
        if (grade == null) throw new InvalidInputException("Grade must be between G1 and G5.");
        if (!grade.fits(salary)) {
            throw new InvalidInputException("Salary RM " + Json.number(salary) + " is outside the "
                    + grade.code() + " band (" + grade.band() + ").");
        }
    }

    // ---- reviews ----

    // All reviews, or one employee's, newest first.
    static String reviewsJson(String employeeId) throws EmployeeNotFoundException {
        if (employeeId != null && !employeeId.isEmpty()) Data.getEmployee(employeeId);
        else employeeId = null;
        Review[] list = Data.reviewsOf(employeeId);
        String[] items = new String[list.length];
        for (int i = 0; i < list.length; i++) items[i] = list[list.length - 1 - i].toJson();
        return Json.array(items, items.length);
    }

    // Adds a review: active employee, past quarter, scores 1-5, one per quarter
    static Review addReview(String employeeId, int year, int quarter, double quality, double delivery,
                            double teamwork, double attendance, String comment) throws HrException {
        Employee e = Data.getEmployee(employeeId);
        requireActive(e);
        LocalDate today = LocalDate.now();
        if (quarter < 1 || quarter > 4) throw new InvalidInputException("Quarter must be 1, 2, 3 or 4.");
        if (year < 2000 || year > today.getYear() || (year == today.getYear() && quarter > quarterOf(today))) {
            throw new InvalidInputException("Cannot review " + year + "-Q" + quarter + ": it is in the future.");
        }
        int q = checkScore(quality, "Quality");
        int d = checkScore(delivery, "Delivery");
        int t = checkScore(teamwork, "Teamwork");
        int a = checkScore(attendance, "Attendance");
        if (Data.hasReview(e.getId(), year, quarter)) {
            throw new InvalidInputException(e.getId() + " already has a review for " + year + "-Q" + quarter
                    + ". Only one review per quarter is allowed.");
        }
        Review r = new Review(Data.nextReviewId(), e.getId(), year, quarter, q, d, t, a, today,
                comment == null ? "" : comment.trim());
        Data.add(r);
        Data.saveReviews();
        return r;
    }

    // The last 8 quarters for the review form (default: last finished quarter)
    static String reviewPeriodsJson() {
        LocalDate today = LocalDate.now();
        int[] last = lastFinishedQuarter(today);
        int q = today.getYear() * 4 + quarterOf(today) - 1; // quarters counted since year 0
        String[] items = new String[8];
        for (int i = 0; i < 8; i++) {
            int year = (q - i) / 4, quarter = (q - i) % 4 + 1;
            items[i] = Json.obj("year", year, "quarter", quarter, "label", year + " Q" + quarter);
        }
        return Json.obj("year", last[0], "quarter", last[1], "periods", Json.raw(Json.array(items, 8)));
    }

    // The overall score of four draft scores, without saving anything
    static String reviewPreview(double quality, double delivery, double teamwork, double attendance)
            throws InvalidReviewScoreException {
        double overall = (checkScore(quality, "Quality") + checkScore(delivery, "Delivery")
                + checkScore(teamwork, "Teamwork") + checkScore(attendance, "Attendance")) / 4.0;
        return Json.obj("overall", overall, "highlight", overall >= Employee.MIN_PROMOTION_AVERAGE);
    }

    private static int checkScore(double score, String kpi) throws InvalidReviewScoreException {
        if (Double.isNaN(score)) throw new InvalidReviewScoreException(kpi + " score is missing. Give a score from 1 to 5.");
        if (score < 1 || score > 5 || score != Math.floor(score)) {
            throw new InvalidReviewScoreException(kpi + " score " + Json.number(score)
                    + " is invalid. Scores must be whole numbers from 1 to 5.");
        }
        return (int) score;
    }

    // ---- leave ----

    // All leave, or one employee's, newest start date first.
    static String leaveJson(String employeeId) throws EmployeeNotFoundException {
        if (employeeId != null && !employeeId.isEmpty()) Data.getEmployee(employeeId);
        else employeeId = null;
        Leave[] list = Data.leaveOf(employeeId);
        for (int i = 1; i < list.length; i++) { // insertion sort, newest first
            Leave current = list[i];
            int j = i - 1;
            while (j >= 0 && list[j].startDate().isBefore(current.startDate())) {
                list[j + 1] = list[j];
                j--;
            }
            list[j + 1] = current;
        }
        String[] items = new String[list.length];
        for (int i = 0; i < list.length; i++) items[i] = list[i].toJson();
        return Json.array(items, items.length);
    }

    // Days used in a year: [annual, medical, emergency]
    static int[] leaveUsed(Employee e, int year) {
        int[] used = new int[3];
        for (Leave l : Data.leaveOf(e.getId())) {
            if (l.startDate().getYear() != year) continue;
            switch (l.type()) {
                case Leave.ANNUAL -> used[0] += l.days();
                case Leave.MEDICAL -> used[1] += l.days();
                case Leave.EMERGENCY -> used[2] += l.days();
                default -> { }
            }
        }
        return used;
    }

    // Annual days left this year.
    static int annualLeft(Employee e, int year) {
        return e.getAnnualLeaveEntitlement() - leaveUsed(e, year)[0];
    }

    static String balanceJson(Employee e, int year) {
        int[] used = leaveUsed(e, year);
        return Json.obj("year", year, "entitlement", e.getAnnualLeaveEntitlement(), "annualUsed", used[0],
                "remaining", e.getAnnualLeaveEntitlement() - used[0], "medicalUsed", used[1], "emergencyUsed", used[2]);
    }

    // Medical + emergency (unplanned) leave days in the 12 months before today.
    static int unplannedDaysLastYear(String employeeId, LocalDate today) {
        int days = 0;
        for (Leave l : Data.leaveOf(employeeId)) {
            if (!l.type().equals(Leave.ANNUAL) && l.overlaps(today.minusMonths(12), today)) days += l.days();
        }
        return days;
    }

    // Checks a draft leave request without saving it
    static String leavePreview(String employeeId, String type, String startText, String endText) throws HrException {
        Employee e = null;
        if (employeeId != null && !employeeId.isEmpty()) {
            e = Data.getEmployee(employeeId);
            requireActive(e);
        }
        type = oneOf(type, Leave.TYPES, "Leave type");
        LocalDate start;
        int days = 0;
        try {
            start = parseDate(startText, "Start date");
            LocalDate end = parseDate(endText, "End date");
            days = workingDays(start, end);
            checkLeavePeriod(e, start, end, days);
        } catch (InvalidInputException problem) {
            return leavePreviewJson(days, null, false, problem.getMessage());
        }
        if (e == null || !type.equals(Leave.ANNUAL)) return leavePreviewJson(days, null, false, null);
        int left = annualLeft(e, start.getYear());
        int after = left - days;
        // the form's balance panel only shows the current year
        Integer shownAfter = start.getYear() == LocalDate.now().getYear() ? after : null;
        String warning = after < 0 ? "Only " + left + " annual day(s) left for " + start.getYear()
                + ". The system will reject this request." : null;
        return leavePreviewJson(days, shownAfter, after < 0, warning);
    }

    private static String leavePreviewJson(int days, Integer after, boolean insufficient, String warning) {
        return Json.obj("workingDays", days, "remainingAfter", after, "insufficientBalance", insufficient,
                "warning", warning);
    }

    // Records leave: valid dates, no overlap, enough annual leave
    static Leave addLeave(String employeeId, String type, String startText, String endText, String reason)
            throws HrException {
        Employee e = Data.getEmployee(employeeId);
        requireActive(e);
        type = oneOf(type, Leave.TYPES, "Leave type");
        LocalDate start = parseDate(startText, "Start date");
        LocalDate end = parseDate(endText, "End date");
        int days = workingDays(start, end);
        checkLeavePeriod(e, start, end, days);
        if (type.equals(Leave.ANNUAL)) {
            int left = annualLeft(e, start.getYear());
            if (left - days < 0) {
                throw new InsufficientLeaveBalanceException("Not enough annual leave: requested " + days
                        + " day(s) but only " + left + " of " + e.getAnnualLeaveEntitlement()
                        + " day(s) remain for " + start.getYear() + ".");
            }
        }
        Leave l = new Leave(Data.nextLeaveId(), e.getId(), type, start, end, reason == null ? "" : reason.trim());
        Data.add(l);
        Data.saveLeave();
        return l;
    }

    private static void checkLeavePeriod(Employee e, LocalDate start, LocalDate end, int days) throws InvalidInputException {
        if (end.isBefore(start)) {
            throw new InvalidInputException("End date (" + end + ") cannot be before start date (" + start + ").");
        }
        if (days == 0) {
            throw new InvalidInputException("The selected dates fall on a weekend, so there are no working days to record.");
        }
        if (e == null) return;
        for (Leave existing : Data.leaveOf(e.getId())) {
            if (existing.overlaps(start, end)) {
                throw new InvalidInputException("These dates overlap existing " + existing.type().toLowerCase()
                        + " leave (" + existing.startDate() + " to " + existing.endDate() + ").");
            }
        }
    }

    // ---- small checks and date helpers used everywhere ----

    // Text must not be empty. Returns it trimmed.
    static String requireText(String value, String field) throws InvalidInputException {
        if (value == null || value.trim().isEmpty()) throw new InvalidInputException(field + " is required.");
        return value.trim();
    }

    // Value must be one of the options (any case)
    static String oneOf(String value, String[] options, String field) throws InvalidInputException {
        if (value != null) {
            for (String option : options) {
                if (option.equalsIgnoreCase(value.trim())) return option;
            }
        }
        throw new InvalidInputException(field + " must be one of: " + String.join(", ", options) + ".");
    }

    static void requirePositive(double value, String field) throws InvalidInputException {
        if (Double.isNaN(value)) throw new InvalidInputException(field + " must be a number.");
        if (value <= 0) throw new InvalidInputException(field + " must be greater than 0.");
    }

    // A date typed by the user (yyyy-MM-dd), with a readable error.
    static LocalDate parseDate(String text, String field) throws InvalidInputException {
        if (text == null || text.trim().isEmpty()) throw new InvalidInputException(field + " is required (format yyyy-MM-dd).");
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidInputException(field + " '" + text + "' is not a valid date (use yyyy-MM-dd).");
        }
    }

    // Whole months between two dates.
    static int monthsBetween(LocalDate from, LocalDate to) {
        return (int) ChronoUnit.MONTHS.between(from, to);
    }

    // Working days (Monday to Friday) from start to end, both included.
    static int workingDays(LocalDate start, LocalDate end) {
        int days = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) days++;
        }
        return days;
    }

    // The quarter (1 to 4) a date falls in
    static int quarterOf(LocalDate date) {
        return (date.getMonthValue() - 1) / 3 + 1;
    }

    // Last finished quarter as {year, quarter}
    static int[] lastFinishedQuarter(LocalDate today) {
        int quarter = quarterOf(today) - 1, year = today.getYear();
        if (quarter == 0) {
            quarter = 4;
            year--;
        }
        return new int[] { year, quarter };
    }

    // The promotion rule checklist as a JSON array.
    static String rulesJson(Employee.Rule[] rules) {
        String[] items = new String[rules.length];
        for (int i = 0; i < rules.length; i++) items[i] = rules[i].toJson();
        return Json.array(items, items.length);
    }
}
