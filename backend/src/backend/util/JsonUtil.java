package backend.util;

/**
 * Tiny helper for building JSON strings by hand (no external libraries).
 *
 * Example:
 *   "{" + JsonUtil.pair("id", "E001") + "," + JsonUtil.pair("grade", 3) + "}"
 *   gives  {"id":"E001","grade":3}
 */
public class JsonUtil {

    /** Wraps a Java string in double quotes and escapes special characters. */
    public static String quote(String text) {
        if (text == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n");  break;
                case '\r': sb.append("\\r");  break;
                case '\t': sb.append("\\t");  break;
                default:
                    if (c < 0x20) {
                        // other control characters must be written as \\u00XX
                        String hex = Integer.toHexString(c);
                        sb.append("\\u");
                        for (int p = hex.length(); p < 4; p++) {
                            sb.append('0');
                        }
                        sb.append(hex);
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    /** Formats a number with at most 2 decimal places (e.g. 4.25, 7200.0). */
    public static String number(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "null";
        }
        double rounded = Math.round(value * 100.0) / 100.0;
        if (rounded == Math.rint(rounded) && Math.abs(rounded) < 1e15) {
            return Long.toString((long) rounded); // 7200 instead of 7200.0
        }
        return Double.toString(rounded);
    }

    // ---- "key":value pairs -------------------------------------------------

    public static String pair(String key, String value) {
        return quote(key) + ":" + quote(value);
    }

    public static String pair(String key, int value) {
        return quote(key) + ":" + value;
    }

    public static String pair(String key, double value) {
        return quote(key) + ":" + number(value);
    }

    public static String pair(String key, boolean value) {
        return quote(key) + ":" + value;
    }

    /** For values that are already JSON (objects, arrays). */
    public static String pairRaw(String key, String rawJson) {
        return quote(key) + ":" + (rawJson == null ? "null" : rawJson);
    }

    // ---- arrays -------------------------------------------------------------

    /** Joins already-built JSON values into a JSON array: [a,b,c]. */
    public static String array(String[] jsonItems, int count) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(jsonItems[i]);
        }
        return sb.append(']').toString();
    }

    /** Builds a JSON array of strings: ["a","b"]. */
    public static String stringArray(String[] values, int count) {
        String[] quoted = new String[count];
        for (int i = 0; i < count; i++) {
            quoted[i] = quote(values[i]);
        }
        return array(quoted, count);
    }

    /** Adds extra "key":value pairs to the end of an existing JSON object. */
    public static String addFields(String objectJson, String extraPairs) {
        String body = objectJson.substring(0, objectJson.length() - 1); // drop the final }
        boolean empty = body.trim().equals("{");
        return body + (empty ? "" : ",") + extraPairs + "}";
    }

    /** The standard error body: {"error":"ExceptionName","message":"..."} */
    public static String error(String errorName, String message) {
        return "{" + pair("error", errorName) + "," + pair("message", message) + "}";
    }
}
