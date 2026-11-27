package backend.model;

import backend.util.JsonUtil;

/**
 * The result of checking one promotion rule, e.g.
 *   name   = "At least 12 months at current grade"
 *   passed = false
 *   detail = "Only 8 months at G2 – needs 12"
 */
public class RuleCheck {

    private final String name;
    private final boolean passed;
    private final String detail;

    public RuleCheck(String name, boolean passed, String detail) {
        this.name = name;
        this.passed = passed;
        this.detail = detail;
    }

    public String getName() { return name; }
    public boolean isPassed() { return passed; }
    public String getDetail() { return detail; }

    public String toJson() {
        return "{" + JsonUtil.pair("rule", name) + "," + JsonUtil.pair("passed", passed) + ","
                + JsonUtil.pair("detail", detail) + "}";
    }

    /** Converts an array of checks to a JSON array. */
    public static String toJsonArray(RuleCheck[] checks) {
        String[] items = new String[checks.length];
        for (int i = 0; i < checks.length; i++) {
            items[i] = checks[i].toJson();
        }
        return JsonUtil.array(items, items.length);
    }
}
