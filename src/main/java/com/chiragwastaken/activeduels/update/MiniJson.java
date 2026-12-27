package com.chiragwastaken.activeduels.update;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON reader for the GitHub Releases API response.
 *
 * <p>ActiveDuels has no runtime dependencies, so this tiny recursive-descent parser handles the
 * subset of JSON used by the release feed: objects, arrays, strings, numbers, booleans and null.</p>
 */
final class MiniJson {
    private final String text;
    private int pos;

    private MiniJson(String text) {
        this.text = text == null ? "" : text;
    }

    static Object parse(String text) {
        MiniJson parser = new MiniJson(text);
        parser.skipWhitespace();
        Object value = parser.readValue();
        parser.skipWhitespace();
        if (parser.pos != parser.text.length()) {
            throw new IllegalArgumentException("Unexpected trailing JSON content at position " + parser.pos);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> asObject(Object value) {
        if (value instanceof Map) {
            return (Map<String, Object>) value;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    static List<Object> asList(Object value) {
        if (value instanceof List) {
            return (List<Object>) value;
        }
        return null;
    }

    static String asString(Object value) {
        return value instanceof String ? (String) value : null;
    }

    static boolean asBoolean(Object value) {
        return Boolean.TRUE.equals(value);
    }

    static long asLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return 0L;
    }

    private Object readValue() {
        skipWhitespace();
        if (pos >= text.length()) {
            throw new IllegalArgumentException("Unexpected end of JSON");
        }
        char c = text.charAt(pos);
        switch (c) {
            case '{':
                return readObject();
            case '[':
                return readArray();
            case '"':
                return readString();
            case 't':
                expect("true");
                return Boolean.TRUE;
            case 'f':
                expect("false");
                return Boolean.FALSE;
            case 'n':
                expect("null");
                return null;
            default:
                if (c == '-' || (c >= '0' && c <= '9')) {
                    return readNumber();
                }
                throw new IllegalArgumentException("Unexpected JSON character '" + c + "' at position " + pos);
        }
    }

    private Map<String, Object> readObject() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        pos++;
        skipWhitespace();
        if (peek('}')) {
            pos++;
            return map;
        }
        while (true) {
            skipWhitespace();
            if (!peek('"')) {
                throw new IllegalArgumentException("Expected JSON object key at position " + pos);
            }
            String key = readString();
            skipWhitespace();
            if (!peek(':')) {
                throw new IllegalArgumentException("Expected ':' in JSON object at position " + pos);
            }
            pos++;
            map.put(key, readValue());
            skipWhitespace();
            if (peek(',')) {
                pos++;
                continue;
            }
            if (peek('}')) {
                pos++;
                return map;
            }
            throw new IllegalArgumentException("Expected ',' or '}' in JSON object at position " + pos);
        }
    }

    private List<Object> readArray() {
        List<Object> list = new ArrayList<Object>();
        pos++;
        skipWhitespace();
        if (peek(']')) {
            pos++;
            return list;
        }
        while (true) {
            list.add(readValue());
            skipWhitespace();
            if (peek(',')) {
                pos++;
                continue;
            }
            if (peek(']')) {
                pos++;
                return list;
            }
            throw new IllegalArgumentException("Expected ',' or ']' in JSON array at position " + pos);
        }
    }

    private String readString() {
        pos++;
        StringBuilder out = new StringBuilder();
        while (pos < text.length()) {
            char c = text.charAt(pos++);
            if (c == '"') {
                return out.toString();
            }
            if (c != '\\') {
                out.append(c);
                continue;
            }
            if (pos >= text.length()) {
                throw new IllegalArgumentException("Unterminated JSON escape");
            }
            char esc = text.charAt(pos++);
            switch (esc) {
                case '"':
                case '\\':
                case '/':
                    out.append(esc);
                    break;
                case 'b':
                    out.append('\b');
                    break;
                case 'f':
                    out.append('\f');
                    break;
                case 'n':
                    out.append('\n');
                    break;
                case 'r':
                    out.append('\r');
                    break;
                case 't':
                    out.append('\t');
                    break;
                case 'u':
                    if (pos + 4 > text.length()) {
                        throw new IllegalArgumentException("Invalid JSON unicode escape");
                    }
                    String hex = text.substring(pos, pos + 4);
                    try {
                        out.append((char) Integer.parseInt(hex, 16));
                    } catch (NumberFormatException ex) {
                        throw new IllegalArgumentException("Invalid JSON unicode escape: " + hex);
                    }
                    pos += 4;
                    break;
                default:
                    throw new IllegalArgumentException("Invalid JSON escape \\" + esc);
            }
        }
        throw new IllegalArgumentException("Unterminated JSON string");
    }

    private Number readNumber() {
        int start = pos;
        if (peek('-')) {
            pos++;
        }
        while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
            pos++;
        }
        boolean decimal = false;
        if (peek('.')) {
            decimal = true;
            pos++;
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                pos++;
            }
        }
        if (pos < text.length() && (text.charAt(pos) == 'e' || text.charAt(pos) == 'E')) {
            decimal = true;
            pos++;
            if (pos < text.length() && (text.charAt(pos) == '+' || text.charAt(pos) == '-')) {
                pos++;
            }
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                pos++;
            }
        }
        String token = text.substring(start, pos);
        try {
            return decimal ? (Number) Double.valueOf(token) : (Number) Long.valueOf(token);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid JSON number: " + token);
        }
    }

    private void expect(String literal) {
        if (!text.startsWith(literal, pos)) {
            throw new IllegalArgumentException("Expected '" + literal + "' in JSON at position " + pos);
        }
        pos += literal.length();
    }

    private boolean peek(char c) {
        return pos < text.length() && text.charAt(pos) == c;
    }

    private void skipWhitespace() {
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\uFEFF') {
                pos++;
            } else {
                break;
            }
        }
    }
}
