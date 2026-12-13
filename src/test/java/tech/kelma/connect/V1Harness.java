package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** API v1 over the fake Kelma: requests in JSON, replies as maps, and operations waited for. */
final class V1Harness {
    final FakeKelma kelma = new FakeKelma();
    final FakeScreens screens = new FakeScreens();
    final FakeAccounts accounts = new FakeAccounts();
    final Settings settings;
    final Origins origins;
    final V1Context context;
    final V1Api api;

    V1Harness(Path dir) throws Exception {
        settings = Settings.load(dir.resolve("config.json"));
        origins = new Origins(settings, origin -> Origins.NOT_NOW);
        context = new V1Context(new Lookups(kelma, new Ids()), screens, accounts, origins, settings);
        api = V1Api.withEveryMethod(context);
    }

    /** The reply to a raw request body. */
    Object raw(String body) throws Exception {
        return api.reply(Json.parse(body), null);
    }

    Map<?, ?> reply(String method, String params) throws Exception {
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\""
                + (params == null ? "" : ",\"params\":" + params) + "}";
        return (Map<?, ?>) raw(request);
    }

    Object result(String method, String params) throws Exception {
        Map<?, ?> reply = reply(method, params);
        assertEquals(null, reply.get("error"), method + ": " + reply.get("error"));
        return reply.get("result");
    }

    Map<?, ?> map(String method, String params) throws Exception {
        return (Map<?, ?>) result(method, params);
    }

    /** The error of a request that fails: its {@code data.type}, then its message, as "type: message". */
    String error(String method, String params) throws Exception {
        Map<?, ?> error = (Map<?, ?>) reply(method, params).get("error");
        assertNotNull(error, method + " should fail");
        return ((Map<?, ?>) error.get("data")).get("type") + ": " + error.get("message");
    }

    Map<?, ?> errorObject(String method, String params) throws Exception {
        Map<?, ?> error = (Map<?, ?>) reply(method, params).get("error");
        assertNotNull(error, method + " should fail");
        return error;
    }

    /** Starts an operation and waits (at most five seconds) until it finishes; its final record. */
    Map<?, ?> finish(String method, String params) throws Exception {
        Map<?, ?> handle = map(method, params);
        assertEquals(method, handle.get("method"));
        return await((String) handle.get("operationId"));
    }

    Map<?, ?> await(String id) throws Exception {
        for (int i = 0; i < 1000; i++) {
            Map<?, ?> operation = map("operations.get", "{\"operationId\":\"" + id + "\"}");
            if (List.of("succeeded", "failed", "cancelled").contains(operation.get("state"))) {
                return operation;
            }
            Thread.sleep(5);
        }
        return fail("operation " + id + " didn't finish");
    }

    /** An operation's result, which must have succeeded. */
    Object outcome(String method, String params) throws Exception {
        Map<?, ?> operation = finish(method, params);
        assertEquals("succeeded", operation.get("state"), method + ": " + operation.get("error"));
        return operation.get("result");
    }

    /** An operation's error as "type: message", which must have failed. */
    String failure(String method, String params) throws Exception {
        Map<?, ?> operation = finish(method, params);
        assertEquals("failed", operation.get("state"), method + " should fail");
        Map<?, ?> error = (Map<?, ?>) operation.get("error");
        return ((Map<?, ?>) error.get("data")).get("type") + ": " + error.get("message");
    }

    static String id(long id) {
        return "\"" + id + "\"";
    }
}
