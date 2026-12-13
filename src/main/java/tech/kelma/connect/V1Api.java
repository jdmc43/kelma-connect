package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Anki-Connect's API v1 at {@code /api/v1}: JSON-RPC 2.0 with named parameters. A request (or a batch of up to 100)
 * gets a reply object (or array); a notification, which has no {@code id}, gets none, and since only reads may run
 * for one and a read's reply would be dropped, nothing runs. Methods marked "operation" reply with a handle and run
 * in order in {@link Operations}; {@code api.execute} runs commands one after another and gathers their outcomes.
 */
final class V1Api {
    static final int MAX_BATCH = 100;
    static final int MAX_COMMANDS = 100;
    static final int MAX_BODY = 16 << 20;
    private static final Set<String> NOT_IN_EXECUTE = Set.of("api.execute", "application.exit", "profiles.switch");

    /** A completed method's work. */
    @FunctionalInterface
    interface Handler {
        Object run(V1Params params);
    }

    /** An operation: checks its parameters at once, and gives the work to run later. */
    @FunctionalInterface
    interface Starter {
        Supplier<Object> start(V1Params params);
    }

    /** One method: its name, whether it reads, writes or runs as an operation, and the parameters it takes. */
    static final class Method {
        final String name;
        final Handler handler;
        final Starter starter;
        final boolean reads;
        boolean collection = true;
        final List<String> params = new ArrayList<>();
        final List<String> required = new ArrayList<>();

        private Method(String name, Handler handler, Starter starter, boolean reads) {
            this.name = name;
            this.handler = handler;
            this.starter = starter;
            this.reads = reads;
        }

        /** The parameters it takes; a name ending in "!" is required. */
        Method takes(String... names) {
            for (String name : names) {
                boolean must = name.endsWith("!");
                String bare = must ? name.substring(0, name.length() - 1) : name;
                params.add(bare);
                if (must) {
                    required.add(bare);
                }
            }
            return this;
        }

        /** Not about the collection: no {@code session}. */
        Method application() {
            collection = false;
            return this;
        }
    }

    private final V1Context context;
    private final Map<String, Method> methods = new TreeMap<>();
    private final Map<String, String> unsupported = new TreeMap<>();

    V1Api(V1Context context) {
        this.context = context;
        read("api.describe", params -> describe()).application();
        operation("api.execute", this::execute).takes("commands!").application();
        read("access.requestPermission", params -> permission(params.origin())).application();
        read("operations.get", params -> context.operations.get(params.text("operationId")))
                .takes("operationId!").application();
        write("operations.cancel", params -> context.operations.cancel(params.text("operationId")))
                .takes("operationId!").application();
    }

    /** API v1 with every method KelmaConnect answers, and why it can't answer the others. */
    static V1Api withEveryMethod(V1Context context) {
        V1Api api = new V1Api(context);
        V1Cards cards = new V1Cards(context);
        V1Scheduling scheduling = new V1Scheduling(context, cards);
        new V1Collection(context).registerInto(api);
        new V1Notes(context).registerInto(api);
        cards.registerInto(api);
        scheduling.registerInto(api);
        new V1Decks(context).registerInto(api);
        new V1NoteTypes(context).registerInto(api);
        new V1Media(context).registerInto(api);
        new V1Gui(context, cards, scheduling).registerInto(api);
        api.unsupported("collection.refresh", "Kelma's collection is never stale: Anki rereads its collection after "
                + "another program changed it.");
        api.unsupported("collection.checkIntegrity", "Kelma has no Check Database.");
        api.unsupported("notes.planConversion", "Kelma can't move a note to another note type.");
        api.unsupported("notes.convert", "Kelma can't move a note to another note type.");
        api.unsupported("notes.findEmpty", "Kelma has no empty-cards tool.");
        api.unsupported("tags.deleteUnused", "Kelma's tags exist only on notes, so none can be unused.");
        api.unsupported("media.getDirectory", "Kelma keeps media in its own storage, not a folder.");
        api.unsupported("statistics.getHtml", "Kelma's statistics are its own; it has no Anki HTML report.");
        api.unsupported("advanced.cards.update", "Kelma doesn't have Anki's raw card columns.");
        api.unsupported("scheduling.repositionNewCards", "Kelma has no new-card positions: new cards come in the order "
                + "their deck's options set.");
        api.unsupported("advanced.reviews.import", "Kelma works a card's schedule out from its history, so imported "
                + "reviews would reschedule it.");
        return api;
    }

    Method read(String name, Handler handler) {
        return add(new Method(name, handler, null, true));
    }

    Method write(String name, Handler handler) {
        return add(new Method(name, handler, null, false));
    }

    Method operation(String name, Starter starter) {
        return add(new Method(name, null, starter, false));
    }

    private Method add(Method method) {
        methods.put(method.name, method);
        return method;
    }

    /** A method Kelma Review can't do, answered with {@code unsupportedCapability} and why. */
    void unsupported(String name, String reason) {
        unsupported.put(name, reason);
    }

    /** The reply to a request body (already parsed): a reply object, an array for a batch, or null for none. */
    Object reply(Object body, String origin) {
        if (body instanceof List<?> batch) {
            if (batch.isEmpty() || batch.size() > MAX_BATCH) {
                return failure(null, V1Error.invalidRequest(batch.isEmpty() ? "A batch can't be empty."
                        : "A batch can hold at most " + MAX_BATCH + " requests."));
            }
            List<Object> replies = new ArrayList<>();
            for (Object request : batch) {
                Object reply = one(request, origin);
                if (reply != null) {
                    replies.add(reply);
                }
            }
            return replies.isEmpty() ? null : replies;
        }
        return one(body, origin);
    }

    static Map<String, Object> parseFailure(String message) {
        return failure(null, V1Error.parse(message));
    }

    private Object one(Object request, String origin) {
        if (!(request instanceof Map<?, ?> fields)) {
            return failure(null, V1Error.invalidRequest("A request must be an object."));
        }
        Object id = fields.get("id");
        boolean validId = id == null || id instanceof String || id instanceof Long
                || id instanceof java.math.BigInteger;
        if (!validId) {
            return failure(null, V1Error.invalidRequest("id must be a string, an integer or null."));
        }
        for (Object key : fields.keySet()) {
            if (!Set.of("jsonrpc", "id", "method", "params").contains(String.valueOf(key))) {
                return failure(id, V1Error.invalidRequest("A request can't have " + key + "."));
            }
        }
        if (!"2.0".equals(fields.get("jsonrpc"))) {
            return failure(id, V1Error.invalidRequest("jsonrpc must be \"2.0\"."));
        }
        if (!(fields.get("method") instanceof String name) || name.isEmpty()) {
            return failure(id, V1Error.invalidRequest("method must be a string."));
        }
        if (!fields.containsKey("id")) {
            return null;
        }
        try {
            return success(id, call(name, fields.get("params"), origin));
        } catch (V1Error failed) {
            return failure(id, failed);
        } catch (RuntimeException failed) {
            return failure(id, V1Error.internal(describe(failed)));
        }
    }

    /** Runs one method: its result, or the handle of the operation it started. */
    private Object call(String name, Object rawParams, String origin) {
        Method method = method(name);
        V1Params params = check(method, rawParams, origin);
        if (method.starter == null) {
            return V1Context.kelma(() -> method.handler.run(params));
        }
        Supplier<Object> work = V1Context.kelma(() -> method.starter.start(params));
        String session = method.collection ? context.session() : null;
        return context.operations.start(name, session, () -> {
            if (session != null && !session.equals(context.session())) {
                throw V1Error.staleSession();
            }
            return work.get();
        });
    }

    private Method method(String name) {
        Method method = methods.get(name);
        if (method == null) {
            String reason = unsupported.get(name);
            throw reason != null ? V1Error.unsupported(reason).with("method", name) : V1Error.unknownMethod(name);
        }
        return method;
    }

    /** The parameters, checked against what the method takes; a collection method's session must be current. */
    private V1Params check(Method method, Object rawParams, String origin) {
        V1Params params = V1Params.of(rawParams, origin);
        List<String> allowed = new ArrayList<>(method.params);
        if (method.collection) {
            allowed.add("session");
        }
        params.only(allowed);
        for (String name : method.required) {
            if (!params.has(name)) {
                throw V1Params.missing(name, "given");
            }
        }
        if (method.collection) {
            context.checkSession(params);
        }
        return params;
    }

    /** Checks each command's shape now; the operation runs them in order, each to its final outcome. */
    private Supplier<Object> execute(V1Params params) {
        List<Object> commands = params.list("commands");
        if (commands.size() > MAX_COMMANDS) {
            throw V1Error.invalidParams("api.execute runs at most " + MAX_COMMANDS + " commands.")
                    .with("pointer", "/commands");
        }
        for (int i = 0; i < commands.size(); i++) {
            String at = "/commands/" + i;
            if (!(commands.get(i) instanceof Map<?, ?> command) || !(command.get("method") instanceof String name)
                    || name.isEmpty() || !Set.of("method", "params").containsAll(command.keySet())
                    || (command.get("params") != null && !(command.get("params") instanceof Map<?, ?>))) {
                throw V1Error.invalidParams("Each command is {\"method\": \"…\", \"params\": {…}}.")
                        .with("pointer", at);
            }
            if (NOT_IN_EXECUTE.contains(name)) {
                throw V1Error.invalidParams(name + " can't run inside api.execute.").with("pointer", at + "/method");
            }
        }
        String pinned = context.session();
        String origin = params.origin();
        return () -> {
            List<Object> items = new ArrayList<>();
            for (int i = 0; i < commands.size(); i++) {
                Map<?, ?> command = (Map<?, ?>) commands.get(i);
                String name = (String) command.get("method");
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("index", i);
                item.put("method", name);
                try {
                    item.put("result", inline(name, command.get("params"), origin, pinned));
                } catch (V1Error failed) {
                    item.put("error", failed.toJson());
                } catch (RuntimeException failed) {
                    item.put("error", V1Error.internal(describe(failed)).toJson());
                }
                items.add(item);
            }
            return Map.of("items", items);
        };
    }

    /** One command inside {@code api.execute}: an operation runs here to its result, not as an operation of its own. */
    private Object inline(String name, Object rawParams, String origin, String pinned) {
        Method method = method(name);
        if (method.collection && !pinned.equals(context.session())) {
            throw V1Error.staleSession();
        }
        V1Params params = check(method, rawParams, origin);
        if (method.starter == null) {
            return V1Context.kelma(() -> method.handler.run(params));
        }
        return V1Context.kelma(() -> method.starter.start(params).get());
    }

    private Map<String, Object> permission(String origin) {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("permission", context.origins.ask(origin) ? "granted" : "denied");
        answer.put("requireApiKey", context.settings.requiresKey());
        return answer;
    }

    /** The methods, their parameters, the limits, and the methods Kelma Review can't do. */
    private Map<String, Object> describe() {
        List<Object> list = new ArrayList<>();
        Map<String, Object> schemas = new LinkedHashMap<>();
        for (Method method : methods.values()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", method.name);
            entry.put("scope", method.collection ? "collection" : "application");
            entry.put("completion", method.starter == null ? "completed" : "operation");
            entry.put("readOnly", method.reads);
            list.add(entry);
            Map<String, Object> properties = new LinkedHashMap<>();
            method.params.forEach(name -> properties.put(name, Map.of()));
            if (method.collection) {
                properties.put("session", Map.of("type", "string", "minLength", 1));
            }
            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", "object");
            schema.put("properties", properties);
            schema.put("required", method.required);
            schema.put("additionalProperties", false);
            schemas.put(method.name, schema);
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("title", "KelmaConnect API v1 parameters");
        schema.put("methods", schemas);
        schema.put("unsupported", unsupported);
        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("maxBodyBytes", MAX_BODY);
        limits.put("maxBatchRequests", MAX_BATCH);
        limits.put("maxExecuteCommands", MAX_COMMANDS);
        limits.put("maxPageSize", 1000);
        limits.put("maxMediaBytes", V1Media.MAX_MEDIA);
        limits.put("cursorLifetimeSeconds", 600);
        limits.put("operationRetentionSeconds", 3600);
        Map<String, Object> description = new LinkedHashMap<>();
        description.put("apiMajor", 1);
        description.put("ankiVersion", "Kelma Review, KelmaConnect " + KelmaConnectPlugin.version());
        description.put("schema", schema);
        description.put("methods", list);
        description.put("limits", limits);
        return description;
    }

    private static Map<String, Object> success(Object id, Object result) {
        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("jsonrpc", "2.0");
        reply.put("id", id);
        reply.put("result", result);
        return reply;
    }

    private static Map<String, Object> failure(Object id, V1Error error) {
        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("jsonrpc", "2.0");
        reply.put("id", id);
        reply.put("error", error.toJson());
        return reply;
    }

    private static String describe(RuntimeException failed) {
        return failed.getMessage() == null ? failed.getClass().getSimpleName() : failed.getMessage();
    }
}
