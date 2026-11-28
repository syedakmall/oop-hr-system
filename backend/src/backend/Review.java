package backend;

import java.time.LocalDate;

// Quarterly review with 4 scores (1 to 5). Overall = their average.
// File line: id,employeeId,year,quarter,quality,delivery,teamwork,attendance,reviewDate,comment
public record Review(String id, String employeeId, int year, int quarter, int quality, int delivery,
                     int teamwork, int attendance, LocalDate reviewDate, String comment) {

    public double overall() {
        return (quality + delivery + teamwork + attendance) / 4.0;
    }

    // true when the overall score reaches the 3.5 promotion bar
    public boolean meetsTarget() {
        return overall() >= Employee.MIN_PROMOTION_AVERAGE;
    }

    // e.g. "2026-Q3"
    public String period() {
        return year + "-Q" + quarter;
    }

    // A number that sorts reviews in time order: 2026 Q3 -> 20263.
    public int sortKey() {
        return year * 10 + quarter;
    }

    public String toJson() {
        return Json.obj("id", id, "employeeId", employeeId, "year", year, "quarter", quarter, "period", period(),
                "quality", quality, "delivery", delivery, "teamwork", teamwork, "attendance", attendance,
                "overall", overall(), "meetsTarget", meetsTarget(), "reviewDate", Data.text(reviewDate), "comment", comment);
    }

    public String toLine() {
        return id + "," + employeeId + "," + year + "," + quarter + "," + quality + "," + delivery + ","
                + teamwork + "," + attendance + "," + Data.text(reviewDate) + "," + Data.esc(comment);
    }

    public static Review fromLine(String line) {
        String[] f = line.split(",", -1);
        return new Review(f[0], f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]),
                Integer.parseInt(f[5]), Integer.parseInt(f[6]), Integer.parseInt(f[7]), Data.date(f[8]), Data.unesc(f[9]));
    }
}
