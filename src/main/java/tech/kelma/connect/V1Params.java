package tech.kelma.connect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * An API v1 method's named parameters, read strictly as the guide asks: unknown properties are rejected, types are
 * checked, and entity ids are positive int64 numbers in decimal strings. A wrong shape is {@code invalidParams}.
 */
final class V1Params {
    private static final Pattern ENTITY_ID = Pattern.compile("^[1-9][0-9]{0,18}$");

    private final Map<String, Object> values;
    private final String origin;

    private V1Params(Map<String, Object> values, String origin) {
        this.values = values;
        this.origin = origin;
    }

    /** A request's parameters, and the browser origin it came from (null outside a browser). */
    static V1Params of(Object params, String origin) {
        if (params == null) {
            return new V1Params(Map.of(), origin);
        }
        if (!(params instanceof Map<?, ?> map)) {
            throw V1Error.invalidParams("params must be an object of named parameters.");
        }
        return new V1Params(object(map), origin);
    }

    /** An object nested in the parameters, read the same way. */
    static V1Params nested(Object value, String name, String... allowed) {
        if (!(value instanceof Map<?, ?> map)) {
            throw missing(name, "an object");
        }
        V1Params params = new V1Params(object(map), null);
        for (String key : params.values.keySet()) {
            if (!List.of(allowed).contains(key)) {
                throw V1Error.invalidParams("Unknown property: " + name + "/" + key + ".")
                        .with("pointer", "/" + name + "/" + key);
            }
        }
        return params;
    }

    private static Map<String, Object> object(Map<?, ?> map) {
        Map<String, Object> values = new LinkedHashMap<>();
        map.forEach((key, value) -> values.put(String.valueOf(key), value));
        return values;
    }

    String origin() {
        return origin;
    }

    /** Fails for a property the method doesn't take. */
    V1Params only(Collection<String> allowed) {
        for (String key : values.keySet()) {
            if (!allowed.contains(key)) {
                throw V1Error.invalidParams("Unknown parameter: " + key + ".").with("pointer", "/" + key);
            }
        }
        return this;
    }

    boolean has(String name) {
        return values.containsKey(name);
    }

    Object raw(String name) {
        return values.get(name);
    }

    Map<String, Object> asMap() {
        return values;
    }

    String text(String name) {
        Object value = values.get(name);
        if (!(value instanceof String text) || text.isEmpty()) {
            throw missing(name, "a non-empty string");
        }
        return text;
    }

    /** A string that may be empty; null when absent. */
    String optionalText(String name) {
        Object value = values.get(name);
        if (value == null && !values.containsKey(name)) {
            return null;
        }
        if (!(value instanceof String text)) {
            throw missing(name, "a string");
        }
        return text;
    }

    boolean bool(String name, boolean fallback) {
        Object value = values.get(name);
        if (value == null && !values.containsKey(name)) {
            return fallback;
        }
        if (!(value instanceof Boolean flag)) {
            throw missing(name, "true or false");
        }
        return flag;
    }

    long integer(String name, long fallback, long min, long max) {
        Object value = values.get(name);
        if (value == null && !values.containsKey(name)) {
            return fallback;
        }
        return integer(value, name, min, max);
    }

    long requiredInteger(String name, long min, long max) {
        if (!values.containsKey(name)) {
            throw missing(name, "an integer");
        }
        return integer(values.get(name), name, min, max);
    }

    static long integer(Object value, String name, long min, long max) {
        if (!(value instanceof Number number) || number.doubleValue() != Math.rint(number.doubleValue())) {
            throw missing(name, "an integer");
        }
        long n = number.longValue();
        if (n < min || n > max) {
            throw V1Error.invalidParams(name + " must be between " + min + " and " + max + ".")
                    .with("pointer", "/" + name);
        }
        return n;
    }

    long entityId(String name) {
        return entityId(values.get(name), name);
    }

    static long entityId(Object value, String name) {
        if (!(value instanceof String text) || !ENTITY_ID.matcher(text).matches()) {
            throw missing(name, "an id: a positive integer as a decimal string");
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException tooLarge) {
            throw missing(name, "an id no larger than 9223372036854775807");
        }
    }

    List<Long> entityIds(String name) {
        List<Long> ids = new ArrayList<>();
        int i = 0;
        for (Object item : list(name)) {
            ids.add(entityId(item, name + "/" + i++));
        }
        return ids;
    }

    /** An entity id, or null when absent. */
    Long optionalEntityId(String name) {
        return values.containsKey(name) ? entityId(name) : null;
    }

    List<Object> list(String name) {
        Object value = values.get(name);
        if (!(value instanceof List<?> list)) {
            throw missing(name, "an array");
        }
        return new ArrayList<>(list);
    }

    List<String> strings(String name) {
        List<String> strings = new ArrayList<>();
        for (Object item : list(name)) {
            if (!(item instanceof String text)) {
                throw missing(name, "an array of strings");
            }
            strings.add(text);
        }
        return strings;
    }

    Map<String, Object> object(String name) {
        Object value = values.get(name);
        if (!(value instanceof Map<?, ?> map)) {
            throw missing(name, "an object");
        }
        return object(map);
    }

    /** A {@code Reference}: exactly one of {@code {"id": "…"}} or {@code {"name": "…"}}. */
    Reference reference(String name) {
        return reference(values.get(name), name);
    }

    List<Reference> references(String name) {
        List<Reference> references = new ArrayList<>();
        int i = 0;
        for (Object item : list(name)) {
            references.add(reference(item, name + "/" + i++));
        }
        return references;
    }

    static Reference reference(Object value, String name) {
        if (!(value instanceof Map<?, ?> map) || map.size() != 1) {
            throw missing(name, "a reference: {\"id\": \"…\"} or {\"name\": \"…\"}");
        }
        if (map.containsKey("id")) {
            return new Reference(entityId(map.get("id"), name + "/id"), null);
        }
        if (map.get("name") instanceof String text && !text.isEmpty()) {
            return new Reference(null, text);
        }
        throw missing(name, "a reference: {\"id\": \"…\"} or {\"name\": \"…\"}");
    }

    /** A {@code FieldValues} object: field names to HTML strings. */
    static Map<String, String> fieldValues(Object value, String name) {
        if (!(value instanceof Map<?, ?> map)) {
            throw missing(name, "an object of field names to strings");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getValue() instanceof String text) || String.valueOf(entry.getKey()).isEmpty()) {
                throw missing(name + "/" + entry.getKey(), "a string");
            }
            fields.put(String.valueOf(entry.getKey()), text);
        }
        return fields;
    }

    static V1Error missing(String name, String what) {
        return V1Error.invalidParams(name + " must be " + what + ".").with("pointer", "/" + name);
    }

    /** A deck, preset or note type by id or by name. */
    record Reference(Long id, String name) {
        @Override
        public String toString() {
            return id != null ? "id " + id : "\"" + name + "\"";
        }
    }
}
