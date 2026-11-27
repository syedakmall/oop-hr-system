package backend;

import backend.HrException.InvalidInputException;

// Builds and reads JSON by hand (no libraries)
public class Json {

    // Already-built JSON that must not be quoted again
    public record Raw(String json) {}

    public static Raw raw(String json) {
        return new Raw(json);
    }

    // Builds an object from key, value, key, value ...
    public static String obj(Object... keysAndValues) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < keysAndValues.length; i += 2) {
            if (i > 0) sb.append(',');
            sb.append(quote((String) keysAndValues[i])).append(':').append(value(keysAndValues[i + 1]));
        }
        return sb.append('}').toString();
    }

    // One value as JSON text. Doubles get at most 2 decimals.
    public static String value(Object v) {
        if (v == null) return "null";
        if (v instanceof Raw r) return r.json() == null ? "null" : r.json();
        if (v instanceof String s) return quote(s);
        if (v instanceof Double d) return number(d);
        return v.toString(); // Integer, Long, Boolean
    }

    // Joins already-built JSON values into an array: [a,b,c].
    public static String array(String[] items, int count) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(',');
            sb.append(items[i]);
        }
        return sb.append(']').toString();
    }

    // An array of strings: ["a","b"].
    public static String strings(String[] values, int count) {
        String[] quoted = new String[count];
        for (int i = 0; i < count; i++) quoted[i] = quote(values[i]);
        return array(quoted, count);
    }

    // Adds more key/value pairs to the end of an object that is already built.
    public static String extend(String objectJson, Object... keysAndValues) {
        String extra = obj(keysAndValues);
        return objectJson.substring(0, objectJson.length() - 1) + "," + extra.substring(1);
    }

    // {"error":"ExceptionName","message":"..."}
    public static String error(String name, String message) {
        return obj("error", name, "message", message);
    }

    // 7200.0 -> "7200", 4.256 -> "4.26"
    public static String number(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "null";
        double rounded = Math.round(value * 100.0) / 100.0;
        if (rounded == Math.rint(rounded) && Math.abs(rounded) < 1e15) return Long.toString((long) rounded);
        return Double.toString(rounded);
    }

    // Wraps text in quotes and escapes special characters.
    public static String quote(String text) {
        if (text == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    // ---- reading JSON ----

    // One parsed JSON value. Object and array items are kept in plain arrays.
    public static class Value {
        static final int NULL = 0, BOOLEAN = 1, NUMBER = 2, STRING = 3, ARRAY = 4, OBJECT = 5;

        final int kind;
        String text;     // string value, or the number exactly as typed
        double number;
        boolean bool;
        String[] keys = new String[4];
        Value[] items = new Value[4];
        int size = 0;

        Value(int kind) {
            this.kind = kind;
        }

        void add(String key, Value value) {
            if (size == items.length) {
                String[] biggerKeys = new String[size * 2];
                Value[] biggerItems = new Value[size * 2];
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

        public boolean isNull() { return kind == NULL; }
        public boolean isArray() { return kind == ARRAY; }
        public boolean isObject() { return kind == OBJECT; }
        public boolean isString() { return kind == STRING; }
        public int size() { return size; }
        public Value at(int i) { return items[i]; }

        // The value stored under this key, or null.
        public Value get(String key) {
            if (kind != OBJECT) return null;
            for (int i = 0; i < size; i++) {
                if (keys[i].equals(key)) return items[i];
            }
            return null;
        }

        // Text of a key (numbers and booleans are turned into text), or null.
        public String getString(String key) {
            Value v = get(key);
            return v == null ? null : v.asString();
        }

        public String asString() {
            return switch (kind) {
                case STRING -> text;
                case NUMBER -> number(number);
                case BOOLEAN -> Boolean.toString(bool);
                default -> null;
            };
        }

        // The value as a number, or NaN
        public double asDouble() {
            if (kind == NUMBER) return number;
            if (kind == STRING) {
                try {
                    return Double.parseDouble(text.trim());
                } catch (NumberFormatException e) {
                    return Double.NaN;
                }
            }
            return Double.NaN;
        }
    }

    // Parses JSON text. Throws InvalidInputException if it is invalid.
    public static Value parse(String text) throws InvalidInputException {
        if (text == null || text.isBlank()) throw new InvalidInputException("Request body is empty; expected JSON.");
        Json reader = new Json(text);
        Value value = reader.readValue();
        reader.skipSpaces();
        if (reader.pos != text.length()) throw reader.error("Unexpected extra characters");
        return value;
    }

    private final String text;
    private int pos = 0;

    private Json(String text) {
        this.text = text;
    }

    private Value readValue() throws InvalidInputException {
        skipSpaces();
        char c = peek();
        if (c == '{') return readObject();
        if (c == '[') return readArray();
        if (c == '"') {
            Value v = new Value(Value.STRING);
            v.text = readString();
            return v;
        }
        if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
        if (text.startsWith("true", pos)) return readWord(4, true);
        if (text.startsWith("false", pos)) return readWord(5, false);
        if (text.startsWith("null", pos)) {
            pos += 4;
            return new Value(Value.NULL);
        }
        throw error("Unexpected character '" + c + "'");
    }

    private Value readWord(int length, boolean value) {
        pos += length;
        Value v = new Value(Value.BOOLEAN);
        v.bool = value;
        return v;
    }

    private Value readObject() throws InvalidInputException {
        Value obj = new Value(Value.OBJECT);
        pos++; // {
        skipSpaces();
        if (peek() == '}') {
            pos++;
            return obj;
        }
        while (true) {
            skipSpaces();
            if (peek() != '"') throw error("Expected a quoted key");
            String key = readString();
            skipSpaces();
            if (peek() != ':') throw error("Expected ':'");
            pos++;
            obj.add(key, readValue());
            skipSpaces();
            char c = peek();
            pos++;
            if (c == '}') return obj;
            if (c != ',') throw error("Expected ',' or '}'");
        }
    }

    private Value readArray() throws InvalidInputException {
        Value arr = new Value(Value.ARRAY);
        pos++; // [
        skipSpaces();
        if (peek() == ']') {
            pos++;
            return arr;
        }
        while (true) {
            arr.add(null, readValue());
            skipSpaces();
            char c = peek();
            pos++;
            if (c == ']') return arr;
            if (c != ',') throw error("Expected ',' or ']'");
        }
    }

    private String readString() throws InvalidInputException {
        pos++; // opening quote
        StringBuilder sb = new StringBuilder();
        while (pos < text.length()) {
            char c = text.charAt(pos++);
            if (c == '"') return sb.toString();
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (pos >= text.length()) break;
            char e = text.charAt(pos++);
            switch (e) {
                case 'n' -> sb.append('\n');
                case 't' -> sb.append('\t');
                case 'r' -> sb.append('\r');
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'u' -> {
                    if (pos + 4 > text.length()) throw error("Bad \\u escape");
                    try {
                        sb.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                    } catch (NumberFormatException bad) {
                        throw error("Bad \\u escape");
                    }
                    pos += 4;
                }
                default -> sb.append(e); // \" \\ and \/
            }
        }
        throw error("Unterminated string");
    }

    private Value readNumber() throws InvalidInputException {
        int start = pos;
        while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0) pos++;
        String token = text.substring(start, pos);
        if (!token.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) throw error("Invalid number");
        Value v = new Value(Value.NUMBER);
        v.text = token;
        v.number = Double.parseDouble(token);
        return v;
    }

    private void skipSpaces() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
    }

    private char peek() throws InvalidInputException {
        if (pos >= text.length()) throw error("Unexpected end of JSON");
        return text.charAt(pos);
    }

    private InvalidInputException error(String what) {
        return new InvalidInputException("Malformed JSON: " + what + " at position " + pos + ".");
    }
}
