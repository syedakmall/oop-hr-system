package backend.util;

/**
 * One value from a parsed JSON document (string, number, boolean, null,
 * array or object).
 *
 * Objects and arrays are stored in plain arrays plus a counter
 * (keys[] / items[] / size) instead of Map or List, so that this project
 * never uses the Java Collections Framework.
 */
public class JsonValue {

    public static final int NULL = 0;
    public static final int BOOLEAN = 1;
    public static final int NUMBER = 2;
    public static final int STRING = 3;
    public static final int ARRAY = 4;
    public static final int OBJECT = 5;

    private final int kind;
    private String text;          // for STRING
    private double number;        // for NUMBER
    private boolean bool;         // for BOOLEAN

    // for ARRAY and OBJECT: items[i] is the i-th element (or the value of keys[i])
    private String[] keys = new String[4];
    private JsonValue[] items = new JsonValue[4];
    private int size = 0;

    private JsonValue(int kind) {
        this.kind = kind;
    }

    // ---- factory methods used by JsonParser --------------------------------

    static JsonValue ofNull()               { return new JsonValue(NULL); }
    static JsonValue ofArray()              { return new JsonValue(ARRAY); }
    static JsonValue ofObject()             { return new JsonValue(OBJECT); }

    static JsonValue ofString(String s) {
        JsonValue v = new JsonValue(STRING);
        v.text = s;
        return v;
    }

    static JsonValue ofNumber(double n) {
        JsonValue v = new JsonValue(NUMBER);
        v.number = n;
        return v;
    }

    static JsonValue ofBoolean(boolean b) {
        JsonValue v = new JsonValue(BOOLEAN);
        v.bool = b;
        return v;
    }

    /** Adds a key/value (objects) or an element (arrays, key = null). */
    void add(String key, JsonValue value) {
        if (size == items.length) {            // grow both arrays when full
            String[] biggerKeys = new String[size * 2];
            JsonValue[] biggerItems = new JsonValue[size * 2];
            for (int i = 0; i < size; i++) {
                biggerKeys[i] = keys[i];
                biggerItems[i] = items[i];
            }
            keys = biggerKeys;
            items = biggerItems;
        }
        keys[size] = key;
        items[size] = value;
        size++;
    }

    // ---- reading ----------------------------------------------------------

    public int getKind()      { return kind; }
    public boolean isNull()   { return kind == NULL; }
    public boolean isArray()  { return kind == ARRAY; }
    public boolean isObject() { return kind == OBJECT; }
    public boolean isNumber() { return kind == NUMBER; }
    public int size()         { return size; }

    /** Element i of an array. */
    public JsonValue at(int index) {
        return items[index];
    }

    /** Looks up a key in an object; returns null if missing. */
    public JsonValue get(String key) {
        if (kind != OBJECT) {
            return null;
        }
        for (int i = 0; i < size; i++) {
            if (keys[i].equals(key)) {
                return items[i];
            }
        }
        return null;
    }

    /** The value as text (numbers and booleans are converted too). */
    public String asString() {
        switch (kind) {
            case STRING:  return text;
            case NUMBER:  return JsonUtil.number(number);
            case BOOLEAN: return Boolean.toString(bool);
            default:      return null;
        }
    }

    /** The value as a number; strings like "4500" are converted. NaN if impossible. */
    public double asDouble() {
        if (kind == NUMBER) {
            return number;
        }
        if (kind == STRING) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException e) {
                return Double.NaN;
            }
        }
        return Double.NaN;
    }

    /** Convenience: string value of a key, or null when missing/null. */
    public String getString(String key) {
        JsonValue v = get(key);
        return v == null ? null : v.asString();
    }
}
