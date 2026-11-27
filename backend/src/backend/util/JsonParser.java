package backend.util;

import backend.exception.InvalidInputException;

/**
 * A minimal recursive-descent JSON parser.
 *
 * Used for (1) request bodies sent by the React frontend and
 * (2) responses from the Groq AI API. It returns a JsonValue tree.
 */
public class JsonParser {

    private final String text;
    private int pos = 0;

    private JsonParser(String text) {
        this.text = text;
    }

    /** Parses a full JSON document. Throws InvalidInputException if it is malformed. */
    public static JsonValue parse(String text) throws InvalidInputException {
        if (text == null || text.trim().isEmpty()) {
            throw new InvalidInputException("Request body is empty; expected JSON.");
        }
        JsonParser parser = new JsonParser(text);
        JsonValue value = parser.readValue();
        parser.skipSpaces();
        if (parser.pos != text.length()) {
            throw parser.error("Unexpected extra characters");
        }
        return value;
    }

    private JsonValue readValue() throws InvalidInputException {
        skipSpaces();
        if (pos >= text.length()) {
            throw error("Unexpected end of JSON");
        }
        char c = text.charAt(pos);
        if (c == '{') return readObject();
        if (c == '[') return readArray();
        if (c == '"') return JsonValue.ofString(readString());
        if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
        if (text.startsWith("true", pos))  { pos += 4; return JsonValue.ofBoolean(true); }
        if (text.startsWith("false", pos)) { pos += 5; return JsonValue.ofBoolean(false); }
        if (text.startsWith("null", pos))  { pos += 4; return JsonValue.ofNull(); }
        throw error("Unexpected character '" + c + "'");
    }

    private JsonValue readObject() throws InvalidInputException {
        JsonValue obj = JsonValue.ofObject();
        pos++; // skip {
        skipSpaces();
        if (peek() == '}') {
            pos++;
            return obj;
        }
        while (true) {
            skipSpaces();
            if (peek() != '"') {
                throw error("Expected a quoted key");
            }
            String key = readString();
            skipSpaces();
            expect(':');
            obj.add(key, readValue());
            skipSpaces();
            char c = peek();
            pos++;
            if (c == '}') return obj;
            if (c != ',') throw error("Expected ',' or '}'");
        }
    }

    private JsonValue readArray() throws InvalidInputException {
        JsonValue arr = JsonValue.ofArray();
        pos++; // skip [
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
        pos++; // skip opening quote
        StringBuilder sb = new StringBuilder();
        while (pos < text.length()) {
            char c = text.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (pos >= text.length()) break;
            char e = text.charAt(pos++);
            switch (e) {
                case 'n': sb.append('\n'); break;
                case 't': sb.append('\t'); break;
                case 'r': sb.append('\r'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u':
                    if (pos + 4 > text.length()) throw error("Bad \\u escape");
                    sb.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                    pos += 4;
                    break;
                default: sb.append(e); // covers \" \\ and \/
            }
        }
        throw error("Unterminated string");
    }

    private JsonValue readNumber() throws InvalidInputException {
        int start = pos;
        while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0) {
            pos++;
        }
        try {
            return JsonValue.ofNumber(Double.parseDouble(text.substring(start, pos)));
        } catch (NumberFormatException ex) {
            throw error("Invalid number");
        }
    }

    // ---- small helpers -----------------------------------------------------

    private void skipSpaces() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    private char peek() throws InvalidInputException {
        if (pos >= text.length()) throw error("Unexpected end of JSON");
        return text.charAt(pos);
    }

    private void expect(char c) throws InvalidInputException {
        if (peek() != c) throw error("Expected '" + c + "'");
        pos++;
    }

    private InvalidInputException error(String what) {
        return new InvalidInputException("Malformed JSON: " + what + " at position " + pos + ".");
    }
}
