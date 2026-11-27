package backend.model;

import backend.util.CsvUtil;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * History entry written to promotions.txt every time someone is promoted.
 *
 * File line: id,employeeId,fromGrade,toGrade,oldSalary,newSalary,date,note
 */
public class PromotionRecord {

    private final String id;          // e.g. P001
    private final String employeeId;
    private final int fromGrade;
    private final int toGrade;
    private final double oldSalary;
    private final double newSalary;
    private final LocalDate date;
    private final String note;

    public PromotionRecord(String id, String employeeId, int fromGrade, int toGrade, double oldSalary,
                           double newSalary, LocalDate date, String note) {
        this.id = id;
        this.employeeId = employeeId;
        this.fromGrade = fromGrade;
        this.toGrade = toGrade;
        this.oldSalary = oldSalary;
        this.newSalary = newSalary;
        this.date = date;
        this.note = note;
    }

    public String getId() { return id; }
    public String getEmployeeId() { return employeeId; }
    public int getFromGrade() { return fromGrade; }
    public int getToGrade() { return toGrade; }
    public double getOldSalary() { return oldSalary; }
    public double getNewSalary() { return newSalary; }
    public LocalDate getDate() { return date; }
    public String getNote() { return note; }

    public String toFileLine() {
        return id + "," + employeeId + "," + fromGrade + "," + toGrade + "," + oldSalary + ","
                + newSalary + "," + DateUtil.format(date) + "," + CsvUtil.escape(note);
    }

    public static PromotionRecord fromFileLine(String line) {
        String[] f = CsvUtil.split(line);
        return new PromotionRecord(f[0], f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]),
                Double.parseDouble(f[4]), Double.parseDouble(f[5]), DateUtil.parseOrNull(f[6]),
                CsvUtil.unescape(f[7]));
    }

    public String toJson() {
        return "{" + JsonUtil.pair("id", id) + "," + JsonUtil.pair("employeeId", employeeId) + ","
                + JsonUtil.pair("fromGrade", "G" + fromGrade) + "," + JsonUtil.pair("toGrade", "G" + toGrade) + ","
                + JsonUtil.pair("oldSalary", oldSalary) + "," + JsonUtil.pair("newSalary", newSalary) + ","
                + JsonUtil.pair("date", DateUtil.format(date)) + "," + JsonUtil.pair("note", note) + "}";
    }
}
