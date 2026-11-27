package backend.service;

import backend.exception.EmployeeNotFoundException;
import backend.exception.InvalidInputException;
import backend.exception.NotEligibleForPromotionException;
import backend.model.Employee;
import backend.model.FullTimeEmployee;
import backend.model.Grade;
import backend.model.Intern;
import backend.model.LeaveBalance;
import backend.model.PromotionAssessment;
import backend.model.PromotionContext;
import backend.model.PromotionRecord;
import backend.model.ReadinessResult;
import backend.model.Review;
import backend.model.RuleCheck;
import backend.repository.EmployeeRepository;
import backend.repository.GradeRepository;
import backend.repository.PromotionRepository;
import backend.repository.ReviewRepository;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Promotion logic: eligibility check, readiness score and performing the promotion.
 */
public class PromotionService {

    private final EmployeeRepository employeeRepository;
    private final ReviewRepository reviewRepository;
    private final PromotionRepository promotionRepository;
    private final GradeRepository gradeRepository;
    private final LeaveService leaveService;
    private final ReadinessCalculator readinessCalculator = new ReadinessCalculator();

    public PromotionService(EmployeeRepository employeeRepository, ReviewRepository reviewRepository,
                            PromotionRepository promotionRepository, GradeRepository gradeRepository,
                            LeaveService leaveService) {
        this.employeeRepository = employeeRepository;
        this.reviewRepository = reviewRepository;
        this.promotionRepository = promotionRepository;
        this.gradeRepository = gradeRepository;
        this.leaveService = leaveService;
    }

    /** Eligibility + readiness for one employee (by ID). */
    public PromotionAssessment check(String employeeId) throws EmployeeNotFoundException {
        return assess(employeeRepository.getById(employeeId));
    }

    /**
     * Builds the full assessment. The employee object itself decides which
     * rules apply (polymorphic checkPromotionEligibility). If it throws
     * NotEligibleForPromotionException we CATCH it here and keep its checklist
     * and reason, so the manager can see exactly which rules failed.
     */
    public PromotionAssessment assess(Employee employee) {
        LocalDate today = LocalDate.now();
        Review[] reviews = reviewRepository.findByEmployee(employee.getId());
        PromotionContext ctx = buildContext(employee, reviews, today);

        RuleCheck[] checks;
        boolean eligible;
        String reason = "";
        try {
            checks = employee.checkPromotionEligibility(ctx);
            eligible = true;
        } catch (NotEligibleForPromotionException e) {
            checks = e.getChecks();
            eligible = false;
            reason = e.getMessage();
        }

        // Deactivated employees can never be promoted: add that as the first rule.
        if (!employee.isActive()) {
            RuleCheck[] withActive = new RuleCheck[checks.length + 1];
            withActive[0] = new RuleCheck("Employee is active", false, "Employee is deactivated");
            for (int i = 0; i < checks.length; i++) {
                withActive[i + 1] = checks[i];
            }
            checks = withActive;
            eligible = false;
            reason = employee.getId() + " is deactivated and cannot be promoted.";
        }

        int unplanned = leaveService.unplannedDaysLast12Months(employee.getId(), today);
        ReadinessResult readiness = readinessCalculator.calculate(employee, reviews, unplanned, today);
        LeaveBalance balance = leaveService.getBalance(employee, today.getYear());

        boolean conversion = employee instanceof Intern;
        Grade current = gradeRepository.findByLevel(employee.getGrade());
        Grade target = conversion ? gradeRepository.findByLevel(1) : gradeRepository.findByLevel(employee.getGrade() + 1);

        return new PromotionAssessment(employee, checks, eligible, reason, readiness, reviews, balance,
                unplanned, ctx, current, target, conversion);
    }

    /**
     * Performs a promotion (or intern conversion) with the given new salary.
     *
     * @throws NotEligibleForPromotionException if a rule fails or the salary is outside the new band
     * @throws InvalidInputException if the employee is deactivated or the salary is invalid
     */
    public PromotionRecord promote(String employeeId, double newSalary, String note)
            throws EmployeeNotFoundException, InvalidInputException, NotEligibleForPromotionException {

        Employee employee = employeeRepository.getById(employeeId);
        EmployeeService.requireActive(employee);
        if (Double.isNaN(newSalary) || newSalary <= 0) {
            throw new InvalidInputException("New salary must be a number greater than 0.");
        }

        LocalDate today = LocalDate.now();
        Review[] reviews = reviewRepository.findByEmployee(employee.getId());

        // Throws NotEligibleForPromotionException – this time we let it travel up to the API layer.
        RuleCheck[] checks = employee.checkPromotionEligibility(buildContext(employee, reviews, today));

        boolean conversion = employee instanceof Intern;
        int newGrade = conversion ? 1 : employee.getGrade() + 1;
        Grade band = gradeRepository.findByLevel(newGrade);
        if (!band.isWithinBand(newSalary)) {
            throw new NotEligibleForPromotionException("New salary RM " + JsonUtil.number(newSalary)
                    + " is outside the " + band.getCode() + " band (" + band.bandText() + ").", checks);
        }
        if (!conversion && newSalary < employee.getSalary()) {
            throw new InvalidInputException("New salary cannot be lower than the current salary (RM "
                    + JsonUtil.number(employee.getSalary()) + ").");
        }

        int oldGrade = employee.getGrade();
        double oldSalary = employee.getSalary();
        String defaultNote;

        if (conversion) {
            // Replace the Intern object with a new FullTimeEmployee object (same ID and history)
            Employee converted = new FullTimeEmployee(employee.getId(), employee.getName(), employee.getEmail(),
                    employee.getDepartment(), employee.getPosition().replace("Intern", "Executive").trim(),
                    1, newSalary, employee.getJoinDate(), today, true, FullTimeEmployee.DEFAULT_ALLOWANCE);
            employeeRepository.update(converted);
            defaultNote = "Converted from Intern to Full-time";
        } else {
            employee.setGrade(newGrade);
            employee.setSalary(newSalary);
            employee.setGradeStartDate(today);
            employeeRepository.update(employee);
            defaultNote = "Promoted from G" + oldGrade + " to G" + newGrade;
        }

        String finalNote = (note == null || note.trim().isEmpty()) ? defaultNote : note.trim();
        PromotionRecord record = new PromotionRecord(promotionRepository.nextId(), employee.getId(),
                oldGrade, newGrade, oldSalary, newSalary, today, finalNote);
        promotionRepository.add(record);
        return record;
    }

    /** Promotion history (newest first), optionally for one employee. */
    public PromotionRecord[] history(String employeeId) throws EmployeeNotFoundException {
        if (employeeId == null || employeeId.isEmpty()) {
            return promotionRepository.getAllNewestFirst();
        }
        employeeRepository.getById(employeeId);
        return promotionRepository.findByEmployee(employeeId);
    }

    /** Works out the numbers the promotion rules need. */
    private PromotionContext buildContext(Employee employee, Review[] reviews, LocalDate today) {
        int monthsOfService = DateUtil.monthsBetween(employee.getJoinDate(), today);
        int monthsAtGrade = DateUtil.monthsBetween(employee.getGradeStartDate(), today);

        double avgLastTwo = 0;
        if (reviews.length >= 2) {
            avgLastTwo = (reviews[reviews.length - 1].getOverall() + reviews[reviews.length - 2].getOverall()) / 2;
        }
        double avgAll = 0;
        for (Review r : reviews) {
            avgAll += r.getOverall();
        }
        if (reviews.length > 0) {
            avgAll /= reviews.length;
        }

        int monthsSincePromotion = -1;
        PromotionRecord[] past = promotionRepository.findByEmployee(employee.getId()); // newest first
        if (past.length > 0) {
            monthsSincePromotion = DateUtil.monthsBetween(past[0].getDate(), today);
        }
        return new PromotionContext(monthsOfService, monthsAtGrade, reviews.length, avgLastTwo, avgAll,
                monthsSincePromotion);
    }
}
