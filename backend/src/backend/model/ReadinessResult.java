package backend.model;

import backend.util.JsonUtil;

/**
 * The 0–100 promotion readiness score, plus how it was built up.
 *
 * Components (fixed weights):
 *   Review average 50, Score trend 20, Tenure 15, Attendance & leave 15
 */
public class ReadinessResult {

    // The four parts of the score, kept in parallel arrays
    private final String[] names = new String[4];
    private final double[] points = new double[4];
    private final int[] maxPoints = new int[4];
    private final String[] details = new String[4];
    private int count = 0;

    /** Adds one part of the score. */
    public void addComponent(String name, double earned, int max, String detail) {
        names[count] = name;
        points[count] = earned;
        maxPoints[count] = max;
        details[count] = detail;
        count++;
    }

    /** Total score rounded to a whole number (0–100). */
    public int getTotal() {
        double sum = 0;
        for (int i = 0; i < count; i++) {
            sum += points[i];
        }
        return (int) Math.round(sum);
    }

    /** A short label for the score. */
    public String getBand() {
        int total = getTotal();
        if (total >= 75) return "Strong";
        if (total >= 55) return "Developing";
        return "Needs development";
    }

    public int getCount() { return count; }
    public String getName(int i) { return names[i]; }
    public double getPoints(int i) { return points[i]; }
    public int getMaxPoints(int i) { return maxPoints[i]; }
    public String getDetail(int i) { return details[i]; }

    public String toJson() {
        String[] parts = new String[count];
        for (int i = 0; i < count; i++) {
            parts[i] = "{" + JsonUtil.pair("name", names[i]) + "," + JsonUtil.pair("points", points[i]) + ","
                    + JsonUtil.pair("max", maxPoints[i]) + "," + JsonUtil.pair("detail", details[i]) + "}";
        }
        return "{" + JsonUtil.pair("total", getTotal()) + "," + JsonUtil.pair("band", getBand()) + ","
                + JsonUtil.pairRaw("components", JsonUtil.array(parts, count)) + "}";
    }
}
