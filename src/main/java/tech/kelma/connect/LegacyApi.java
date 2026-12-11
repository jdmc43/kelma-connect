package tech.kelma.connect;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Anki-Connect's legacy API, the one at {@code /} that asbplayer, Yomitan and most tools use: a JSON object with
 * {@code action}, {@code version}, {@code params} and, when a key is set, {@code key}. Versions 5 and 6 reply
 * {@code {"result":...,"error":null}}; a request without a version is version 4 and gets its bare result. Every
 * failure keeps the envelope.
 */
final class LegacyApi {
    /** How deeply {@code multi} may nest. */
    static final int MAX_NESTING = 16;

    /** One action: its parameters, and the request it came in. */
    @FunctionalInterface
    interface Action {
        Object run(Params params, Call call);
    }

    /** Where a request came from: its browser origin (null outside a browser) and how deep in {@code multi}. */
    record Call(String origin, int depth) {
    }

    private final Settings settings;
    private final Origins origins;
    private final Map<String, Action> actions = new TreeMap<>();

    LegacyApi(Settings settings, Origins origins) {
        this.settings = settings;
        this.origins = origins;
        actions.put("version", (params, call) -> Settings.API_VERSION);
        actions.put("requestPermission", (params, call) -> requestPermission(call.origin()));
        actions.put("apiReflect", (params, call) -> apiReflect(params));
        actions.put("multi", this::multi);
    }

    /** The reply to one request, as the client gets it: a bare result (version 4 and below) or the envelope. */
    Object reply(Object request, String origin) {
        return reply(request, new Call(origin, 0));
    }

    private Object reply(Object request, Call call) {
        int version = 4;
        try {
            if (!(request instanceof Map<?, ?> body)) {
                throw new ActionError("request must be an object");
            }
            version = version(body.get("version"));
            if (!(body.get("action") instanceof String name)) {
                throw new ActionError("action must be a string");
            }
            Action action = actions.get(name);
            if (action == null) {
                throw new ActionError("unsupported action");
            }
            if (!name.equals("requestPermission") && settings.requiresKey() && !keyMatches(body.get("key"))) {
                throw new ActionError("valid api key must be provided");
            }
            Object result = action.run(Params.of(body.get("params")), call);
            return version <= 4 ? result : envelope(result, null);
        } catch (ActionError e) {
            return envelope(null, e.getMessage());
        } catch (RuntimeException e) {
            return envelope(null, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private static int version(Object version) {
        if (version == null) {
            return 4;
        }
        return (int) Params.integer(version, "version");
    }

    private boolean keyMatches(Object key) {
        return key instanceof String sent && MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8),
                settings.apiKey.getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, Object> envelope(Object result, String error) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("result", result);
        envelope.put("error", error);
        return envelope;
    }

    private Map<String, Object> requestPermission(String origin) {
        Map<String, Object> answer = new LinkedHashMap<>();
        if (!origins.ask(origin)) {
            answer.put("permission", "denied");
            return answer;
        }
        answer.put("permission", "granted");
        answer.put("requireApikey", settings.requiresKey());
        answer.put("version", Settings.API_VERSION);
        return answer;
    }

    /** The supported actions ({@code scopes} containing "actions"), all or those named in {@code actions}. */
    private Map<String, Object> apiReflect(Params params) {
        Map<String, Object> answer = new LinkedHashMap<>();
        if (!params.list("scopes").contains("actions")) {
            answer.put("scopes", List.of());
            return answer;
        }
        List<Object> asked = params.list("actions");
        List<String> listed = new ArrayList<>();
        for (String name : actions.keySet()) {
            if (!params.has("actions") || asked.contains(name)) {
                listed.add(name);
            }
        }
        answer.put("scopes", List.of("actions"));
        answer.put("actions", listed);
        return answer;
    }

    /** Runs each request in order with its own version and key, carrying on after failures. */
    private List<Object> multi(Params params, Call call) {
        if (!(params.raw("actions") instanceof List<?> requests)) {
            throw new ActionError("actions must be an array of requests");
        }
        if (call.depth() >= MAX_NESTING) {
            throw new ActionError("multi can nest at most " + MAX_NESTING + " levels");
        }
        List<Object> replies = new ArrayList<>();
        for (Object request : requests) {
            replies.add(reply(request, new Call(call.origin(), call.depth() + 1)));
        }
        return replies;
    }

    /** Adds an action (for the collection actions, as Kelma Review's plugin API provides them). */
    void register(String name, Action action) {
        actions.put(name, action);
    }
}
