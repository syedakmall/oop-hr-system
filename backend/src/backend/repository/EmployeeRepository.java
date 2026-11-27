package backend.repository;

import backend.exception.EmployeeNotFoundException;
import backend.model.Employee;
import backend.util.CsvUtil;
import java.io.IOException;

/**
 * Stores all employees in a plain array (no ArrayList / HashMap).
 *
 *   employees[0 .. employeeCount-1]  are the real records,
 *   the rest of the array is empty space that is used as we add more.
 *
 * Every change is saved to data/employees.txt immediately.
 */
public class EmployeeRepository {

    public static final String FILE = "employees.txt";

    private Employee[] employees = new Employee[10];
    private int employeeCount = 0;

    /** Loads every line of employees.txt into the array. */
    public synchronized void load() throws IOException {
        String[] lines = CsvUtil.readLines(FILE);
        employeeCount = 0;
        for (String line : lines) {
            try {
                addToArray(Employee.fromFileLine(line));
            } catch (RuntimeException e) {
                System.err.println("Skipping bad line in " + FILE + ": " + line);
            }
        }
    }

    /** Writes the whole array back to employees.txt. */
    public synchronized void save() {
        String[] lines = new String[employeeCount];
        for (int i = 0; i < employeeCount; i++) {
            lines[i] = employees[i].toFileLine();
        }
        CsvUtil.writeLines(FILE, lines, employeeCount);
    }

    /** Adds a new employee and saves. */
    public synchronized void add(Employee employee) {
        addToArray(employee);
        save();
    }

    /** Returns the employee with this ID, or null if there is none. */
    public synchronized Employee findById(String id) {
        int index = indexOf(id);
        return index == -1 ? null : employees[index];
    }

    /** Like findById, but throws EmployeeNotFoundException instead of returning null. */
    public synchronized Employee getById(String id) throws EmployeeNotFoundException {
        Employee e = findById(id);
        if (e == null) {
            throw new EmployeeNotFoundException("No employee found with ID '" + id + "'.");
        }
        return e;
    }

    /**
     * Replaces the stored employee that has the same ID and saves.
     * (Also used when an Intern object is swapped for a FullTimeEmployee object.)
     */
    public synchronized void update(Employee employee) throws EmployeeNotFoundException {
        int index = indexOf(employee.getId());
        if (index == -1) {
            throw new EmployeeNotFoundException("No employee found with ID '" + employee.getId() + "'.");
        }
        employees[index] = employee;
        save();
    }

    /** Removes an employee by shifting every later element one place left, then saves. */
    public synchronized void remove(String id) throws EmployeeNotFoundException {
        int index = indexOf(id);
        if (index == -1) {
            throw new EmployeeNotFoundException("No employee found with ID '" + id + "'.");
        }
        for (int i = index; i < employeeCount - 1; i++) {
            employees[i] = employees[i + 1];
        }
        employees[employeeCount - 1] = null;
        employeeCount--;
        save();
    }

    /** Copy of the filled part of the array (so callers can loop over it safely). */
    public synchronized Employee[] getAll() {
        Employee[] copy = new Employee[employeeCount];
        for (int i = 0; i < employeeCount; i++) {
            copy[i] = employees[i];
        }
        return copy;
    }

    public synchronized int getCount() {
        return employeeCount;
    }

    /** Next free ID: highest existing number + 1, e.g. E013. */
    public synchronized String nextId() {
        int max = 0;
        for (int i = 0; i < employeeCount; i++) {
            try {
                max = Math.max(max, Integer.parseInt(employees[i].getId().substring(1)));
            } catch (NumberFormatException ignored) {
                // IDs that don't follow E### are ignored
            }
        }
        return String.format("E%03d", max + 1);
    }

    // ---- private array helpers -------------------------------------------

    private int indexOf(String id) {
        for (int i = 0; i < employeeCount; i++) {
            if (employees[i].getId().equalsIgnoreCase(id)) {
                return i;
            }
        }
        return -1;
    }

    private void addToArray(Employee employee) {
        growIfFull();
        employees[employeeCount] = employee;
        employeeCount++;
    }

    /** Doubles the array size when it is full. */
    private void growIfFull() {
        if (employeeCount == employees.length) {
            Employee[] bigger = new Employee[employees.length * 2];
            for (int i = 0; i < employeeCount; i++) {
                bigger[i] = employees[i];
            }
            employees = bigger;
        }
    }
}
