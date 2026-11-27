package backend.service;

import backend.exception.EmployeeNotFoundException;
import backend.exception.InsufficientLeaveBalanceException;
import backend.exception.InvalidInputException;
import backend.model.Employee;
import backend.model.LeaveBalance;
import backend.model.LeaveRecord;
import backend.repository.EmployeeRepository;
import backend.repository.LeaveRepository;
import backend.util.DateUtil;
import backend.util.Validation;
import java.time.LocalDate;

/**
 * Business logic for leave: balances, validation and recording.
 */
public class LeaveService {

    private final LeaveRepository leaveRepository;
    private final EmployeeRepository employeeRepository;

    public LeaveService(LeaveRepository leaveRepository, EmployeeRepository employeeRepository) {
        this.leaveRepository = leaveRepository;
        this.employeeRepository = employeeRepository;
    }

    /** All leave (or one employee's), newest start date first. */
    public LeaveRecord[] list(String employeeId) throws EmployeeNotFoundException {
        LeaveRecord[] result;
        if (employeeId == null || employeeId.isEmpty()) {
            result = leaveRepository.getAll();
        } else {
            employeeRepository.getById(employeeId);
            result = leaveRepository.findByEmployee(employeeId);
        }
        // insertion sort, newest first
        for (int i = 1; i < result.length; i++) {
            LeaveRecord current = result[i];
            int j = i - 1;
            while (j >= 0 && result[j].getStartDate().isBefore(current.getStartDate())) {
                result[j + 1] = result[j];
                j--;
            }
            result[j + 1] = current;
        }
        return result;
    }

    /** Leave used and remaining for one employee in one calendar year. */
    public LeaveBalance getBalance(Employee employee, int year) {
        int annual = 0, medical = 0, emergency = 0;
        for (LeaveRecord r : leaveRepository.findByEmployee(employee.getId())) {
            if (r.getStartDate().getYear() != year) {
                continue;
            }
            switch (r.getType()) {
                case LeaveRecord.ANNUAL:    annual += r.getDays(); break;
                case LeaveRecord.MEDICAL:   medical += r.getDays(); break;
                case LeaveRecord.EMERGENCY: emergency += r.getDays(); break;
            }
        }
        return new LeaveBalance(year, employee.getAnnualLeaveEntitlement(), annual, medical, emergency);
    }

    /** Medical + emergency (unplanned) leave days in the 12 months before `today`. */
    public int unplannedDaysLast12Months(String employeeId, LocalDate today) {
        LocalDate from = today.minusMonths(12);
        int days = 0;
        for (LeaveRecord r : leaveRepository.findByEmployee(employeeId)) {
            if (!r.getType().equals(LeaveRecord.ANNUAL) && r.overlaps(from, today)) {
                days += r.getDays();
            }
        }
        return days;
    }

    /** True if the employee is on leave on the given day. */
    public boolean isOnLeave(String employeeId, LocalDate day) {
        for (LeaveRecord r : leaveRepository.findByEmployee(employeeId)) {
            if (r.overlaps(day, day)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Records leave after checking:
     *  - employee exists and is active
     *  - type is Annual / Medical / Emergency
     *  - end date ≥ start date and at least one working day
     *  - no overlap with the employee's existing leave
     *  - annual leave does not exceed the remaining entitlement (InsufficientLeaveBalanceException)
     */
    public LeaveRecord add(String employeeId, String type, String startText, String endText, String reason)
            throws EmployeeNotFoundException, InvalidInputException, InsufficientLeaveBalanceException {

        Employee employee = employeeRepository.getById(employeeId);
        EmployeeService.requireActive(employee);

        type = Validation.requireOneOf(type, LeaveRecord.TYPES, "Leave type");
        LocalDate start = DateUtil.parse(startText, "Start date");
        LocalDate end = DateUtil.parse(endText, "End date");
        if (end.isBefore(start)) {
            throw new InvalidInputException("End date (" + end + ") cannot be before start date (" + start + ").");
        }
        int days = DateUtil.workingDays(start, end);
        if (days == 0) {
            throw new InvalidInputException("The selected dates fall on a weekend, so there are no working days to record.");
        }

        for (LeaveRecord existing : leaveRepository.findByEmployee(employee.getId())) {
            if (existing.overlaps(start, end)) {
                throw new InvalidInputException("These dates overlap existing " + existing.getType().toLowerCase()
                        + " leave (" + existing.getStartDate() + " to " + existing.getEndDate() + ").");
            }
        }

        if (type.equals(LeaveRecord.ANNUAL)) {
            LeaveBalance balance = getBalance(employee, start.getYear());
            if (days > balance.getRemaining()) {
                throw new InsufficientLeaveBalanceException("Not enough annual leave: requested " + days
                        + " day(s) but only " + balance.getRemaining() + " of " + balance.getEntitlement()
                        + " day(s) remain for " + start.getYear() + ".");
            }
        }

        LeaveRecord record = new LeaveRecord(leaveRepository.nextId(), employee.getId(), type, start, end,
                reason == null ? "" : reason.trim());
        leaveRepository.add(record);
        return record;
    }
}
