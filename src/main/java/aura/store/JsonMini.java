package aura.store;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal self-contained JSON parser/writer (no external dependencies).
 * Supports objects, arrays, strings, numbers, booleans and null — enough for
 * AURA's data files. Used by {@link LocalLibraryStore} and the Phase-1 stores.
 */
public final class JsonMini {

    private final String src;
    private int i;

    private JsonMini(String src) { this.src = src; }

    /** Parse a JSON document; throws IllegalArgumentException on malformed input. */
    public static Object parse(String json) {
        JsonMini p = new JsonMini(json);
        Object v = p.readValue();
        p.skipWs();
        if (!p.eof()) throw new IllegalArgumentException("Unexpected trailing content");
        return v;
    }

    /** Serialize maps/lists/scalars to JSON (pretty, trailing newline). */
    public static String stringify(Object value) {
        StringBuilder sb = new StringBuilder();
        write(value, sb, 0);
        sb.append('\n');
        return sb.toString();
    }

    private Object readValue() {
        skipWs();
        if (eof()) throw new IllegalArgumentException("Unexpected end of JSON");
        char c = src.charAt(i);
        if (c == '{') return readObject();
        if (c == '[') return readArray();
        if (c == '"') return readString();
        if (c == 't') return readLiteral("true", Boolean.TRUE);
        if (c == 'f') return readLiteral("false", Boolean.FALSE);
        if (c == 'n') return readLiteral("null", null);
        if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
        throw new IllegalArgumentException("Unexpected character '" + c + "' at " + i);
    }

    private Map<String, Object> readObject() {
        Map<String, Object> map = new LinkedHashMap<>();
        expect('{');
        skipWs();
        if (peek('}')) { i++; return map; }
        while (true) {
            skipWs();
            String key = readString();
            skipWs();
            expect(':');
            Object val = readValue();
            map.put(key, val);
            skipWs();
            if (peek('}')) { i++; break; }
            expect(',');
        }
        return map;
    }

    private List<Object> readArray() {
        List<Object> list = new ArrayList<>();
        expect('[');
        skipWs();
        if (peek(']')) { i++; return list; }
        while (true) {
            Object v = readValue();
            list.add(v);
            skipWs();
            if (peek(']')) { i++; break; }
            expect(',');
        }
        return list;
    }

    private String readString() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (!eof()) {
            char c = src.charAt(i++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                if (eof()) throw new IllegalArgumentException("Unterminated escape");
                char e = src.charAt(i++);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (i + 4 > src.length()) throw new IllegalArgumentException("Bad unicode escape");
                        int cp = Integer.parseInt(src.substring(i, i + 4), 16);
                        sb.append((char) cp);
                        i += 4;
                        break;
                    default: throw new IllegalArgumentException("Bad escape: \\" + e);
                }
            } else if (c < 0x20) {
                throw new IllegalArgumentException("Control char in string");
            } else {
                sb.append(c);
            }
        }
        throw new IllegalArgumentException("Unterminated string");
    }

    private Number readNumber() {
        int start = i;
        if (peek('-')) i++;
        if (peek('0')) { i++; }
        else { while (!eof() && Character.isDigit(src.charAt(i))) i++; }
        boolean isDouble = false;
        if (peek('.')) { isDouble = true; i++; while (!eof() && Character.isDigit(src.charAt(i))) i++; }
        if (!eof() && (src.charAt(i) == 'e' || src.charAt(i) == 'E')) {
            isDouble = true; i++;
            if (!eof() && (src.charAt(i) == '+' || src.charAt(i) == '-')) i++;
            while (!eof() && Character.isDigit(src.charAt(i))) i++;
        }
        String n = src.substring(start, i);
        try {
            if (isDouble) return Double.parseDouble(n);
            long v = Long.parseLong(n);
            if (v >= Integer.MIN_VALUE && v <= Integer.MAX_VALUE) return (int) v;
            return v;
        } catch (NumberFormatException e) { return Double.parseDouble(n); }
    }

    private Object readLiteral(String lit, Object value) {
        if (src.regionMatches(i, lit, 0, lit.length())) { i += lit.length(); return value; }
        throw new IllegalArgumentException("Expected " + lit + " at " + i);
    }

    private void skipWs() { while (!eof() && Character.isWhitespace(src.charAt(i))) i++; }
    private boolean eof() { return i >= src.length(); }
    private boolean peek(char c) { return !eof() && src.charAt(i) == c; }
    private void expect(char c) { if (eof() || src.charAt(i) != c) throw new IllegalArgumentException("Expected '" + c + "' at " + i); i++; }

    @SuppressWarnings("unchecked")
    private static void write(Object value, StringBuilder sb, int indent) {
        if (value == null) { sb.append("null"); return; }
        if (value instanceof String s) { writeString(s, sb); return; }
        if (value instanceof Number || value instanceof Boolean) { sb.append(value.toString()); return; }
        if (value instanceof Map<?, ?> map) {
            boolean first = true;
            sb.append('{');
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) sb.append(',');
                sb.append('\n');
                indent(sb, indent + 2);
                writeString(String.valueOf(e.getKey()), sb);
                sb.append(": ");
                write(e.getValue(), sb, indent + 2);
                first = false;
            }
            if (!first) { sb.append('\n'); indent(sb, indent); }
            sb.append('}');
            return;
        }
        if (value instanceof List<?> list) {
            boolean first = true;
            sb.append('[');
            for (Object item : list) {
                if (!first) sb.append(',');
                sb.append('\n');
                indent(sb, indent + 2);
                write(item, sb, indent + 2);
                first = false;
            }
            if (!first) { sb.append('\n'); indent(sb, indent); }
            sb.append(']');
            return;
        }
        writeString(String.valueOf(value), sb);
    }

    private static void indent(StringBuilder sb, int n) { for (int k = 0; k < n; k++) sb.append(' '); }

    private static void writeString(String s, StringBuilder sb) {
        sb.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c);
            }
        }
        sb.append('"');
    }
}
