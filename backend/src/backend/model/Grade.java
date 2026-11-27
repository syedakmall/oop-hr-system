package backend.model;

import backend.util.CsvUtil;
import backend.util.JsonUtil;

/**
 * A job grade (G1–G5) with its monthly salary band in RM.
 * Stored in data/grades.txt as:  level,title,minSalary,maxSalary
 */
public class Grade {

    private final int level;
    private final String title;
    private final double minSalary;
    private final double maxSalary;

    public Grade(int level, String title, double minSalary, double maxSalary) {
        this.level = level;
        this.title = title;
        this.minSalary = minSalary;
        this.maxSalary = maxSalary;
    }

    public int getLevel() { return level; }
    public String getCode() { return "G" + level; }
    public String getTitle() { return title; }
    public double getMinSalary() { return minSalary; }
    public double getMaxSalary() { return maxSalary; }

    /** True if the salary falls inside this grade's band (inclusive). */
    public boolean isWithinBand(double salary) {
        return salary >= minSalary && salary <= maxSalary;
    }

    public String bandText() {
        return "RM " + JsonUtil.number(minSalary) + " to RM " + JsonUtil.number(maxSalary);
    }

    public String toFileLine() {
        return level + "," + CsvUtil.escape(title) + "," + minSalary + "," + maxSalary;
    }

    public static Grade fromFileLine(String line) {
        String[] f = CsvUtil.split(line);
        return new Grade(Integer.parseInt(f[0].trim().replace("G", "")), CsvUtil.unescape(f[1]),
                Double.parseDouble(f[2]), Double.parseDouble(f[3]));
    }

    public String toJson() {
        return "{" + JsonUtil.pair("level", level) + "," + JsonUtil.pair("code", getCode()) + ","
                + JsonUtil.pair("title", title) + "," + JsonUtil.pair("minSalary", minSalary) + ","
                + JsonUtil.pair("maxSalary", maxSalary) + "}";
    }
}
