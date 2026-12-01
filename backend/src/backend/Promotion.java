package backend;

import java.time.LocalDate;

// One promotion history entry.
// File line: id,employeeId,fromGrade,toGrade,oldSalary,newSalary,date,note
public record Promotion(String id, String employeeId, int fromGrade, int toGrade, double oldSalary,
                        double newSalary, LocalDate date, String note) {

    public String toJson() {
        return Json.obj("id", id, "employeeId", employeeId, "fromGrade", "G" + fromGrade, "toGrade", "G" + toGrade,
                "oldSalary", oldSalary, "newSalary", newSalary, "date", Data.text(date), "note", note);
    }

    // Same as toJson, plus the employee's name.
    public String toJsonWithName() {
        Employee e = Data.findEmployee(employeeId);
        return Json.extend(toJson(), "name", e == null ? "(unknown)" : e.getName());
    }

    public String toLine() {
        return id + "," + employeeId + "," + fromGrade + "," + toGrade + "," + oldSalary + "," + newSalary + ","
                + Data.text(date) + "," + Data.esc(note);
    }

    public static Promotion fromLine(String line) {
        String[] f = line.split(",", -1);
        return new Promotion(f[0], f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]), Double.parseDouble(f[4]),
                Double.parseDouble(f[5]), Data.date(f[6]), Data.unesc(f[7]));
    }
}
