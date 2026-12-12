package tech.kelma.connect;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A legacy request's parameters, read by the legacy API's input rules: omitted, null or empty-array {@code params}
 * mean none; decimal strings and integral numbers are numbers; booleans may be written as 0/1 or "true"/"false";
 * a list parameter accepts a single item; a null optional argument takes its default; extra parameters are
 * ignored.
 */
final class Params {
    /** The largest integer a JSON client can send exactly (2^53 - 1). */
    private static final long SAFE_INTEGER = 9_007_199_254_740_991L;

    private final Map<String, Object> values;

    private Params(Map<String, Object> values) {
        this.values = values;
    }

    @SuppressWarnings("unchecked")
    static Params of(Object params) {
        if (params == null || (params instanceof List<?> list && list.isEmpty())) {
            return new Params(Map.of());
        }
        if (params instanceof Map<?, ?> map) {
            return new Params((Map<String, Object>) map);
        }
        throw new ActionError("params must be an object");
    }

    Object raw(String name) {
        return values.get(name);
    }

    /** A text parameter that must be there (a number or boolean becomes its text, as the legacy API allows). */
    String text(String name) {
        Object value = values.get(name);
        if (value == null) {
            throw new ActionError(name + " is required");
        }
        if (value instanceof Map<?, ?> || value instanceof List<?>) {
            throw new ActionError(name + " must be text");
        }
        return value instanceof String string ? string : Json.write(value);
    }

    /** A text parameter that may be missing or null. */
    String optionalText(String name) {
        return values.get(name) == null ? null : text(name);
    }

    /** A note id, card id or model id parameter: a list of whole numbers (a single one is a list of one). */
    List<Long> ids(String name) {
        List<Long> ids = new ArrayList<>();
        for (Object value : list(name)) {
            ids.add(integer(value, name));
        }
        return ids;
    }

    boolean has(String name) {
        return values.get(name) != null;
    }

    /** A list parameter: null is empty, a single item is a list of one. */
    List<Object> list(String name) {
        Object value = values.get(name);
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        return List.of(value);
    }

    boolean bool(String name, boolean fallback) {
        return bool(values.get(name), name, fallback);
    }

    static boolean bool(Object value, String name, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof Number number && (number.doubleValue() == 0 || number.doubleValue() == 1)) {
            return number.doubleValue() == 1;
        }
        if (value instanceof String text) {
            switch (text.trim().toLowerCase(Locale.ROOT)) {
                case "true", "1" -> {
                    return true;
                }
                case "false", "0" -> {
                    return false;
                }
                default -> {
                }
            }
        }
        throw new ActionError(name + " must be a boolean");
    }

    /** A whole number, such as an id or a version: a JSON integer, an integral number, or a decimal string. */
    static long integer(Object value, String name) {
        if (value instanceof Long || value instanceof Integer) {
            return ((Number) value).longValue();
        }
        BigDecimal decimal = null;
        if (value instanceof Double number && !number.isNaN() && !number.isInfinite()) {
            decimal = BigDecimal.valueOf(number);
        } else if (value instanceof BigInteger big) {
            decimal = new BigDecimal(big);
        } else if (value instanceof String text && text.trim().matches("[+-]?\\d+")) {
            decimal = new BigDecimal(text.trim());
        }
        if (decimal == null || decimal.stripTrailingZeros().scale() > 0
                || decimal.abs().compareTo(BigDecimal.valueOf(SAFE_INTEGER)) > 0) {
            throw new ActionError(name + " must be a whole number");
        }
        return decimal.longValueExact();
    }
}
