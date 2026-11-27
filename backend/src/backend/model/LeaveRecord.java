package backend.model;

import backend.util.CsvUtil;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * One block of leave taken by an employee.
 * Days are counted as working days (Mon–Fri), start and end inclusive.
 *
 * File line: id,employeeId,type,startDate,endDate,reason
 */
public class LeaveRecord {

    public static final String ANNUAL = "Annual";
    public static final String MEDICAL = "Medical";
    public static final String EMERGENCY = "Emergency";
    public static final String[] TYPES = { ANNUAL, MEDICAL, EMERGENCY };

    private final String id;          // e.g. L001
    private final String employeeId;
    private final String type;        // Annual / Medical / Emergency
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final String reason;

    public LeaveRecord(String id, String employeeId, String type, LocalDate startDate,
                       LocalDate endDate, String reason) {
        this.id = id;
        this.employeeId = employeeId;
        this.type = type;
        this.startDate = startDate;
        this.endDate = endDate;
        this.reason = reason;
    }

    /** Working days covered by this leave. */
    public int getDays() {
        return DateUtil.workingDays(startDate, endDate);
    }

    /** True if this leave shares at least one day with the given date range. */
    public boolean overlaps(LocalDate otherStart, LocalDate otherEnd) {
        return !startDate.isAfter(otherEnd) && !endDate.isBefore(otherStart);
    }

    public String getId() { return id; }
    public String getEmployeeId() { return employeeId; }
    public String getType() { return type; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getReason() { return reason; }

    public String toFileLine() {
        return id + "," + employeeId + "," + type + "," + DateUtil.format(startDate) + ","
                + DateUtil.format(endDate) + "," + CsvUtil.escape(reason);
    }

    public static LeaveRecord fromFileLine(String line) {
        String[] f = CsvUtil.split(line);
        return new LeaveRecord(f[0], f[1], f[2], DateUtil.parseOrNull(f[3]), DateUtil.parseOrNull(f[4]),
                CsvUtil.unescape(f[5]));
    }

    public String toJson() {
        return "{" + JsonUtil.pair("id", id) + "," + JsonUtil.pair("employeeId", employeeId) + ","
                + JsonUtil.pair("type", type) + ","
                + JsonUtil.pair("startDate", DateUtil.format(startDate)) + ","
                + JsonUtil.pair("endDate", DateUtil.format(endDate)) + ","
                + JsonUtil.pair("days", getDays()) + ","
                + JsonUtil.pair("reason", reason) + "}";
    }
}
