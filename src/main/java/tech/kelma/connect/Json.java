package tech.kelma.connect;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON as KelmaConnect's clients send it: objects become {@link LinkedHashMap}s (keeping their order), arrays
 * {@link ArrayList}s, whole numbers {@link Long} (or {@link BigInteger} past a long), other numbers {@link Double},
 * and {@code true}, {@code false} and {@code null} themselves. The plugin keeps no library of its own.
 */
final class Json {
    private Json() {
    }

    /** A malformed document. */
    static final class ParseException extends Exception {
        private static final long serialVersionUID = 1L;

        ParseException(String message, int at) {
            super(message + " at character " + at);
        }
    }

    static Object parse(String text) throws ParseException {
        Reader reader = new Reader(text);
        reader.skipSpace();
        Object value = reader.value(0);
        reader.skipSpace();
        if (reader.at < text.length()) {
            throw new ParseException("Extra data after the JSON value", reader.at);
        }
        return value;
    }

    static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    private static void write(Object value, StringBuilder out) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String string) {
            writeString(string, out);
        } else if (value instanceof Boolean || value instanceof Long || value instanceof Integer
                || value instanceof Short || value instanceof Byte || value instanceof BigInteger) {
            out.append(value);
        } else if (value instanceof Double || value instanceof Float) {
            double number = ((Number) value).doubleValue();
            if (Double.isNaN(number) || Double.isInfinite(number)) {
                throw new IllegalArgumentException("JSON has no " + number);
            }
            out.append(number == Math.rint(number) && Math.abs(number) < 1e16
                    ? BigDecimal.valueOf(number).setScale(1).toPlainString() : Double.toString(number));
        } else if (value instanceof BigDecimal decimal) {
            out.append(decimal.toPlainString());
        } else if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    out.append(", ");
                }
                first = false;
                writeString(String.valueOf(entry.getKey()), out);
                out.append(": ");
                write(entry.getValue(), out);
            }
            out.append('}');
        } else if (value instanceof Collection<?> list) {
            out.append('[');
            boolean first = true;
            for (Object item : list) {
                if (!first) {
                    out.append(", ");
                }
                first = false;
                write(item, out);
            }
            out.append(']');
        } else {
            throw new IllegalArgumentException("Not a JSON value: " + value.getClass().getName());
        }
    }

    private static void writeString(String string, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < string.length(); i++) {
            char c = string.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private static final class Reader {
        /** Deeper documents are refused, so a hostile request can't exhaust the stack. */
        private static final int MAX_DEPTH = 512;

        private final String text;
        private int at;

        Reader(String text) {
            this.text = text;
        }

        void skipSpace() {
            while (at < text.length()) {
                char c = text.charAt(at);
                if (c != ' ' && c != '\t' && c != '\n' && c != '\r') {
                    return;
                }
                at++;
            }
        }

        Object value(int depth) throws ParseException {
            if (depth > MAX_DEPTH) {
                throw new ParseException("The JSON nests too deeply", at);
            }
            if (at >= text.length()) {
                throw new ParseException("Expected a value", at);
            }
            char c = text.charAt(at);
            return switch (c) {
                case '{' -> object(depth);
                case '[' -> array(depth);
                case '"' -> string();
                case 't' -> word("true", Boolean.TRUE);
                case 'f' -> word("false", Boolean.FALSE);
                case 'n' -> word("null", null);
                default -> number();
            };
        }

        private Map<String, Object> object(int depth) throws ParseException {
            Map<String, Object> object = new LinkedHashMap<>();
            at++;
            skipSpace();
            if (peek() == '}') {
                at++;
                return object;
            }
            while (true) {
                skipSpace();
                if (peek() != '"') {
                    throw new ParseException("Expected a property name", at);
                }
                String key = string();
                skipSpace();
                expect(':');
                skipSpace();
                object.put(key, value(depth + 1));
                skipSpace();
                char next = peek();
                at++;
                if (next == '}') {
                    return object;
                }
                if (next != ',') {
                    throw new ParseException("Expected , or }", at - 1);
                }
            }
        }

        private List<Object> array(int depth) throws ParseException {
            List<Object> array = new ArrayList<>();
            at++;
            skipSpace();
            if (peek() == ']') {
                at++;
                return array;
            }
            while (true) {
                skipSpace();
                array.add(value(depth + 1));
                skipSpace();
                char next = peek();
                at++;
                if (next == ']') {
                    return array;
                }
                if (next != ',') {
                    throw new ParseException("Expected , or ]", at - 1);
                }
            }
        }

        private String string() throws ParseException {
            at++;
            StringBuilder out = new StringBuilder();
            while (true) {
                if (at >= text.length()) {
                    throw new ParseException("Unterminated string", at);
                }
                char c = text.charAt(at++);
                if (c == '"') {
                    return out.toString();
                }
                if (c < 0x20) {
                    throw new ParseException("Control character in a string", at - 1);
                }
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                char escape = peek();
                at++;
                switch (escape) {
                    case '"', '\\', '/' -> out.append(escape);
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        if (at + 4 > text.length()) {
                            throw new ParseException("Short \\u escape", at);
                        }
                        try {
                            out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                        } catch (NumberFormatException e) {
                            throw new ParseException("Bad \\u escape", at);
                        }
                        at += 4;
                    }
                    default -> throw new ParseException("Bad escape", at - 1);
                }
            }
        }

        private Object number() throws ParseException {
            int start = at;
            if (peek() == '-') {
                at++;
            }
            while (at < text.length() && "0123456789+-.eE".indexOf(text.charAt(at)) >= 0) {
                at++;
            }
            String literal = text.substring(start, at);
            if (!literal.matches("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?")) {
                throw new ParseException("Expected a value", start);
            }
            if (literal.matches("-?\\d+")) {
                BigInteger whole = new BigInteger(literal);
                return whole.bitLength() < 64 ? (Object) whole.longValue() : whole;
            }
            return Double.parseDouble(literal);
        }

        private Object word(String word, Object value) throws ParseException {
            if (!text.startsWith(word, at)) {
                throw new ParseException("Expected a value", at);
            }
            at += word.length();
            return value;
        }

        private char peek() throws ParseException {
            if (at >= text.length()) {
                throw new ParseException("Unexpected end", at);
            }
            return text.charAt(at);
        }

        private void expect(char c) throws ParseException {
            if (peek() != c) {
                throw new ParseException("Expected " + c, at);
            }
            at++;
        }
    }
}
