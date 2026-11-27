package backend.service;

import backend.exception.DuplicateEmployeeIdException;
import backend.exception.EmployeeNotFoundException;
import backend.exception.InvalidInputException;
import backend.model.ContractEmployee;
import backend.model.Employee;
import backend.model.FullTimeEmployee;
import backend.model.Grade;
import backend.model.Intern;
import backend.repository.EmployeeRepository;
import backend.repository.GradeRepository;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import backend.util.Validation;
import java.time.LocalDate;

/**
 * Business logic for adding, editing and deactivating employees.
 */
public class EmployeeService {

    public static final String[] DEPARTMENTS = { "Engineering", "Finance", "Marketing", "Operations" };
    public static final String[] TYPES = { FullTimeEmployee.TYPE, ContractEmployee.TYPE, Intern.TYPE };

    /** Allowed monthly stipend range for interns (RM). Interns are not on the grade bands. */
    public static final double MIN_STIPEND = 500;
    public static final double MAX_STIPEND = 3000;

    private final EmployeeRepository employeeRepository;
    private final GradeRepository gradeRepository;

    public EmployeeService(EmployeeRepository employeeRepository, GradeRepository gradeRepository) {
        this.employeeRepository = employeeRepository;
        this.gradeRepository = gradeRepository;
    }

    public Employee[] getAll() {
        return employeeRepository.getAll();
    }

    public Employee getById(String id) throws EmployeeNotFoundException {
        return employeeRepository.getById(id);
    }

    public Grade[] getGrades() {
        return gradeRepository.getAll();
    }

    /**
     * Creates a new employee. If id is blank, the next free ID is used.
     *
     * @throws DuplicateEmployeeIdException if the ID already exists
     * @throws InvalidInputException for any missing or invalid field
     */
    public Employee create(String id, String type, String name, String email, String department,
                           String position, int grade, double salary, String joinDateText, String extra)
            throws InvalidInputException, DuplicateEmployeeIdException {

        // --- ID: optional, but must be unique and look like E001 ---
        if (id == null || id.trim().isEmpty()) {
            id = employeeRepository.nextId();
        } else {
            id = id.trim().toUpperCase();
            if (!id.matches("E\\d{3,}")) {
                throw new InvalidInputException("Employee ID must look like E001 (letter E followed by 3 digits).");
            }
            if (employeeRepository.findById(id) != null) {
                throw new DuplicateEmployeeIdException("Employee ID " + id + " is already in use.");
            }
        }

        // --- common fields ---
        type = Validation.requireOneOf(type, TYPES, "Employee type");
        name = Validation.requireText(name, "Name");
        email = checkEmail(email);
        department = Validation.requireOneOf(department, DEPARTMENTS, "Department");
        position = Validation.requireText(position, "Position");
        LocalDate joinDate = DateUtil.parse(joinDateText, "Join date");
        if (joinDate.isAfter(LocalDate.now())) {
            throw new InvalidInputException("Join date cannot be in the future.");
        }
        if (type.equals(Intern.TYPE)) {
            grade = 1; // interns always sit at G1 until they are converted
        }
        checkSalary(type, grade, salary);

        // --- create the right subclass ---
        Employee employee;
        if (type.equals(FullTimeEmployee.TYPE)) {
            employee = new FullTimeEmployee(id, name, email, department, position, grade, salary,
                    joinDate, joinDate, true, 0);
        } else if (type.equals(ContractEmployee.TYPE)) {
            employee = new ContractEmployee(id, name, email, department, position, grade, salary,
                    joinDate, joinDate, true, null);
        } else {
            employee = new Intern(id, name, email, department, position, grade, salary,
                    joinDate, joinDate, true, "");
        }
        if (extra != null && !extra.trim().isEmpty()) {
            employee.setExtraValue(extra); // allowance / contract end date / university
        }

        employeeRepository.add(employee);
        return employee;
    }

    /**
     * Updates the editable fields. A null argument (or NaN salary) means "keep the old value".
     * Grade and type can only change through a promotion.
     */
    public Employee update(String id, String name, String email, String department, String position,
                           double salary, String extra)
            throws EmployeeNotFoundException, InvalidInputException {
        Employee employee = employeeRepository.getById(id);

        if (name != null) employee.setName(Validation.requireText(name, "Name"));
        if (email != null) employee.setEmail(checkEmail(email));
        if (department != null) employee.setDepartment(Validation.requireOneOf(department, DEPARTMENTS, "Department"));
        if (position != null) employee.setPosition(Validation.requireText(position, "Position"));
        if (!Double.isNaN(salary)) {
            checkSalary(employee.getType(), employee.getGrade(), salary);
            employee.setSalary(salary);
        }
        if (extra != null) employee.setExtraValue(extra);

        employeeRepository.update(employee);
        return employee;
    }

    /** Marks an employee as inactive (they stay in the file for history). */
    public Employee setActive(String id, boolean active) throws EmployeeNotFoundException, InvalidInputException {
        Employee employee = employeeRepository.getById(id);
        if (employee.isActive() == active) {
            throw new InvalidInputException(id + " is already " + (active ? "active" : "deactivated") + ".");
        }
        employee.setActive(active);
        employeeRepository.update(employee);
        return employee;
    }

    /** Throws if the employee is deactivated (used before reviews, leave and promotions). */
    public static void requireActive(Employee employee) throws InvalidInputException {
        if (!employee.isActive()) {
            throw new InvalidInputException(employee.getId() + " (" + employee.getName()
                    + ") is deactivated: reviews, leave and promotions are not allowed.");
        }
    }

    // ---- validation helpers -----------------------------------------------

    private String checkEmail(String email) throws InvalidInputException {
        email = Validation.requireText(email, "Email");
        if (!email.contains("@") || !email.contains(".")) {
            throw new InvalidInputException("Email '" + email + "' does not look valid.");
        }
        return email;
    }

    /** Full-time and contract salaries must fit the grade band; interns use the stipend range. */
    private void checkSalary(String type, int gradeLevel, double salary) throws InvalidInputException {
        Validation.requirePositive(salary, type.equals(Intern.TYPE) ? "Stipend" : "Salary");
        if (type.equals(Intern.TYPE)) {
            if (salary < MIN_STIPEND || salary > MAX_STIPEND) {
                throw new InvalidInputException("Intern stipend must be between RM " + JsonUtil.number(MIN_STIPEND)
                        + " and RM " + JsonUtil.number(MAX_STIPEND) + ".");
            }
            return;
        }
        Grade grade = gradeRepository.findByLevel(gradeLevel);
        if (grade == null) {
            throw new InvalidInputException("Grade must be between G1 and G5.");
        }
        if (!grade.isWithinBand(salary)) {
            throw new InvalidInputException("Salary RM " + JsonUtil.number(salary) + " is outside the "
                    + grade.getCode() + " band (" + grade.bandText() + ").");
        }
    }
}
