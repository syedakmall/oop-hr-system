package backend;

import java.time.LocalDate;

// One leave record. Days count Monday to Friday.
// File line: id,employeeId,type,startDate,endDate,reason
public record Leave(String id, String employeeId, String type, LocalDate startDate, LocalDate endDate, String reason) {

    public static final String ANNUAL = "Annual";
    public static final String MEDICAL = "Medical";
    public static final String EMERGENCY = "Emergency";
    public static final String[] TYPES = { ANNUAL, MEDICAL, EMERGENCY };

    public int days() {
        return Hr.workingDays(startDate, endDate);
    }

    // True if this leave shares at least one day with the given dates.
    public boolean overlaps(LocalDate from, LocalDate to) {
        return !startDate.isAfter(to) && !endDate.isBefore(from);
    }

    public String toJson() {
        return Json.obj("id", id, "employeeId", employeeId, "type", type, "startDate", Data.text(startDate),
                "endDate", Data.text(endDate), "days", days(), "reason", reason);
    }

    public String toLine() {
        return id + "," + employeeId + "," + type + "," + Data.text(startDate) + "," + Data.text(endDate) + "," + Data.esc(reason);
    }

    public static Leave fromLine(String line) {
        String[] f = line.split(",", -1);
        return new Leave(f[0], f[1], f[2], Data.date(f[3]), Data.date(f[4]), Data.unesc(f[5]));
    }
}
