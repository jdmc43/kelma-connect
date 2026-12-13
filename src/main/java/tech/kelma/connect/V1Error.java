package tech.kelma.connect;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An API v1 error: a JSON-RPC error with Anki-Connect's code and type ({@code data.type}), and any details clients
 * match on (an item's index, the input that was wrong).
 */
final class V1Error extends RuntimeException {
    private static final long serialVersionUID = 1L;

    static final int PARSE_ERROR = -32700;
    static final int INVALID_REQUEST = -32600;
    static final int METHOD_NOT_FOUND = -32601;
    static final int INVALID_PARAMS = -32602;
    static final int INTERNAL_ERROR = -32603;

    final int code;
    final String type;
    private final transient Map<String, Object> details = new LinkedHashMap<>();

    private V1Error(int code, String type, String message) {
        super(message);
        this.code = code;
        this.type = type;
    }

    /** Adds a detail to {@code data} (beside {@code type}). */
    V1Error with(String key, Object value) {
        details.put(key, value);
        return this;
    }

    Map<String, Object> toJson() {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", getMessage() == null || getMessage().isEmpty() ? type : getMessage());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", type);
        data.putAll(details);
        error.put("data", data);
        return error;
    }

    static V1Error parse(String message) {
        return new V1Error(PARSE_ERROR, "parseError", message);
    }

    static V1Error invalidRequest(String message) {
        return new V1Error(INVALID_REQUEST, "invalidRequest", message);
    }

    static V1Error unknownMethod(String method) {
        return new V1Error(METHOD_NOT_FOUND, "methodNotFound", "Unknown method: " + method + ".");
    }

    static V1Error invalidParams(String message) {
        return new V1Error(INVALID_PARAMS, "invalidParams", message);
    }

    static V1Error internal(String message) {
        return new V1Error(INTERNAL_ERROR, "internalError", message);
    }

    static V1Error notFound(String message) {
        return new V1Error(1001, "notFound", message);
    }

    static V1Error validationFailed(String message) {
        return new V1Error(1002, "validationFailed", message);
    }

    static V1Error editorConflict(String message) {
        return new V1Error(1003, "editorConflict", message);
    }

    static V1Error collectionUnavailable(String message) {
        return new V1Error(1004, "collectionUnavailable", message);
    }

    static V1Error staleSession() {
        return new V1Error(1005, "staleSession", "The collection session changed; get a new one with collection.get.");
    }

    static V1Error unsupported(String message) {
        return new V1Error(1006, "unsupportedCapability", message);
    }

    static V1Error cancelled(String message) {
        return new V1Error(1007, "cancelled", message);
    }

    static V1Error conflict(String message) {
        return new V1Error(1008, "conflict", message);
    }

    static V1Error invalidState(String message) {
        return new V1Error(1009, "invalidState", message);
    }

    static V1Error busy(String message) {
        return new V1Error(1010, "busy", message);
    }

    static V1Error authenticationRequired(String message) {
        return new V1Error(1011, "authenticationRequired", message);
    }

    static V1Error io(String message) {
        return new V1Error(1012, "ioError", message);
    }

    static V1Error invalidSearch(String message) {
        return new V1Error(1013, "invalidSearch", message);
    }

    static V1Error staleCursor() {
        return new V1Error(1014, "staleCursor", "The cursor expired or belongs to another search; search again.");
    }
}
