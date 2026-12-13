package tech.kelma.connect;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/**
 * API v1's long-running operations: a method marked "operation" replies at once with a handle, and its work runs
 * here, one operation at a time, in order. Clients poll {@code operations.get}. Finished records are kept for an
 * hour (at most 1000), and at most 100 can wait or run at once.
 */
final class Operations {
    private static final long KEEP_MILLIS = 60 * 60 * 1000L;
    private static final int MAX_FINISHED = 1000;
    private static final int MAX_ACTIVE = 100;

    private final Map<String, Record> records = new LinkedHashMap<>();
    private final ThreadLocal<Record> running = new ThreadLocal<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "kelma-connect-operations");
        thread.setDaemon(true);
        return thread;
    });

    private static final class Record {
        final String id;
        final String method;
        final String session;
        final long createdAt;
        long updatedAt;
        String state = "queued";
        Object result;
        Map<String, Object> error;
        Future<?> future;

        Record(String id, String method, String session, long now) {
            this.id = id;
            this.method = method;
            this.session = session;
            this.createdAt = now;
            this.updatedAt = now;
        }

        boolean finished() {
            return state.equals("succeeded") || state.equals("failed") || state.equals("cancelled");
        }
    }

    /** Queues [work] for [method] and returns its handle. */
    synchronized Map<String, Object> start(String method, String session, Supplier<Object> work) {
        prune(System.currentTimeMillis());
        if (records.values().stream().filter(record -> !record.finished()).count() >= MAX_ACTIVE) {
            throw V1Error.busy("Too many operations are waiting; try again when some have finished.");
        }
        Record record = new Record(UUID.randomUUID().toString(), method, session, System.currentTimeMillis());
        records.put(record.id, record);
        record.future = worker.submit(() -> run(record, work));
        return handle(record);
    }

    private void run(Record record, Supplier<Object> work) {
        synchronized (this) {
            if (record.finished()) {
                return;
            }
            record.state = "running";
            record.updatedAt = System.currentTimeMillis();
        }
        Object result = null;
        Map<String, Object> error = null;
        running.set(record);
        try {
            result = V1Context.kelma(work);
        } catch (V1Error failed) {
            error = failed.toJson();
        } catch (RuntimeException failed) {
            error = V1Error.internal(failed.getMessage() == null ? failed.toString() : failed.getMessage()).toJson();
        } finally {
            running.remove();
        }
        synchronized (this) {
            record.state = error == null ? "succeeded" : "failed";
            record.result = result;
            record.error = error;
            record.updatedAt = System.currentTimeMillis();
        }
    }

    /** The running operation's id and creation time (on its own thread), or null outside one. */
    String[] current() {
        Record record = running.get();
        return record == null ? null : new String[] {record.id, String.valueOf(record.createdAt)};
    }

    /** Records an operation another KelmaConnect started and this one finished (switching accounts). */
    synchronized void adopt(String id, String method, String session, long createdAt, Object result, V1Error error) {
        Record record = new Record(id, method, session, createdAt);
        record.state = error == null ? "succeeded" : "failed";
        record.result = result;
        record.error = error == null ? null : error.toJson();
        records.put(id, record);
    }

    synchronized Map<String, Object> get(String id) {
        Record record = records.get(id);
        if (record == null) {
            throw V1Error.notFound("No operation " + id + ".");
        }
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("operationId", record.id);
        json.put("method", record.method);
        json.put("session", record.session);
        json.put("createdAt", Instant.ofEpochMilli(record.createdAt).toString());
        json.put("updatedAt", Instant.ofEpochMilli(record.updatedAt).toString());
        json.put("state", record.state);
        json.put("cancellable", record.state.equals("queued"));
        json.put("progress", null);
        if (record.state.equals("succeeded")) {
            json.put("result", record.result);
        } else if (record.finished()) {
            json.put("error", record.error);
        }
        return json;
    }

    /** Cancels a queued operation; a running one goes on (Kelma's work has no cancelling), a finished one is done. */
    synchronized Map<String, Object> cancel(String id) {
        Record record = records.get(id);
        if (record == null) {
            throw V1Error.notFound("No operation " + id + ".");
        }
        if (!record.state.equals("queued")) {
            return Map.of("requested", false);
        }
        record.future.cancel(false);
        record.state = "cancelled";
        record.error = V1Error.cancelled("The operation was cancelled before it started.").toJson();
        record.updatedAt = System.currentTimeMillis();
        return Map.of("requested", true);
    }

    private static Map<String, Object> handle(Record record) {
        Map<String, Object> handle = new LinkedHashMap<>();
        handle.put("operationId", record.id);
        handle.put("method", record.method);
        handle.put("session", record.session);
        return handle;
    }

    private void prune(long now) {
        records.values().removeIf(record -> record.finished() && now - record.updatedAt > KEEP_MILLIS);
        long finished = records.values().stream().filter(Record::finished).count();
        var iterator = records.values().iterator();
        while (finished > MAX_FINISHED && iterator.hasNext()) {
            if (iterator.next().finished()) {
                iterator.remove();
                finished--;
            }
        }
    }

    void close() {
        worker.shutdownNow();
    }
}
