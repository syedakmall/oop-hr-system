package backend.model;

import backend.util.CsvUtil;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * A quarterly performance review with 4 KPIs, each scored 1–5.
 * Overall score = average of the 4 KPIs.
 *
 * File line: id,employeeId,year,quarter,quality,delivery,teamwork,attendance,reviewDate,comment
 */
public class Review {

    private final String id;          // e.g. R001
    private final String employeeId;
    private final int year;
    private final int quarter;        // 1..4
    private final int quality;
    private final int delivery;
    private final int teamwork;
    private final int attendance;
    private final LocalDate reviewDate;
    private final String comment;

    public Review(String id, String employeeId, int year, int quarter, int quality, int delivery,
                  int teamwork, int attendance, LocalDate reviewDate, String comment) {
        this.id = id;
        this.employeeId = employeeId;
        this.year = year;
        this.quarter = quarter;
        this.quality = quality;
        this.delivery = delivery;
        this.teamwork = teamwork;
        this.attendance = attendance;
        this.reviewDate = reviewDate;
        this.comment = comment;
    }

    /** Average of the 4 KPI scores. */
    public double getOverall() {
        return (quality + delivery + teamwork + attendance) / 4.0;
    }

    /** e.g. "2026-Q3" */
    public String getPeriod() {
        return year + "-Q" + quarter;
    }

    /** A number that sorts reviews in time order: 2026 Q3 -> 20263. */
    public int getSortKey() {
        return year * 10 + quarter;
    }

    public String getId() { return id; }
    public String getEmployeeId() { return employeeId; }
    public int getYear() { return year; }
    public int getQuarter() { return quarter; }
    public int getQuality() { return quality; }
    public int getDelivery() { return delivery; }
    public int getTeamwork() { return teamwork; }
    public int getAttendance() { return attendance; }
    public LocalDate getReviewDate() { return reviewDate; }
    public String getComment() { return comment; }

    public String toFileLine() {
        return id + "," + employeeId + "," + year + "," + quarter + "," + quality + "," + delivery + ","
                + teamwork + "," + attendance + "," + DateUtil.format(reviewDate) + ","
                + CsvUtil.escape(comment);
    }

    public static Review fromFileLine(String line) {
        String[] f = CsvUtil.split(line);
        return new Review(f[0], f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]),
                Integer.parseInt(f[4]), Integer.parseInt(f[5]), Integer.parseInt(f[6]),
                Integer.parseInt(f[7]), DateUtil.parseOrNull(f[8]), CsvUtil.unescape(f[9]));
    }

    public String toJson() {
        return "{" + JsonUtil.pair("id", id) + "," + JsonUtil.pair("employeeId", employeeId) + ","
                + JsonUtil.pair("year", year) + "," + JsonUtil.pair("quarter", quarter) + ","
                + JsonUtil.pair("period", getPeriod()) + ","
                + JsonUtil.pair("quality", quality) + "," + JsonUtil.pair("delivery", delivery) + ","
                + JsonUtil.pair("teamwork", teamwork) + "," + JsonUtil.pair("attendance", attendance) + ","
                + JsonUtil.pair("overall", getOverall()) + ","
                + JsonUtil.pair("reviewDate", DateUtil.format(reviewDate)) + ","
                + JsonUtil.pair("comment", comment) + "}";
    }
}
