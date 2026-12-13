package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** API v1's JSON-RPC: requests, batches, notifications, errors, sessions, operations and api.execute. */
class V1ApiTest {
    @TempDir
    Path dir;

    private V1Harness v1;

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
        v1.kelma.note("hund", "Hund", "dog", List.of("animals"));
    }

    @AfterEach
    void tearDown() {
        v1.context.operations.close();
    }

    private static Map<?, ?> error(Object reply) {
        return (Map<?, ?>) ((Map<?, ?>) reply).get("error");
    }

    private static Object type(Object reply) {
        return ((Map<?, ?>) error(reply).get("data")).get("type");
    }

    @Test
    void aRequestGetsItsIdBackWithTheResult() throws Exception {
        Map<?, ?> reply = (Map<?, ?>) v1.raw("{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"tags.list\"}");
        assertEquals("2.0", reply.get("jsonrpc"));
        assertEquals("a", reply.get("id"));
        assertEquals(List.of("animals"), reply.get("result"));
        assertEquals(7L, ((Map<?, ?>) v1.raw("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tags.list\"}")).get("id"));
        Map<?, ?> nullId = (Map<?, ?>) v1.raw("{\"jsonrpc\":\"2.0\",\"id\":null,\"method\":\"tags.list\"}");
        assertTrue(nullId.containsKey("id") && nullId.get("id") == null && nullId.containsKey("result"));
    }

    @Test
    void badRequestsGetJsonRpcErrors() throws Exception {
        Object badId = v1.raw("{\"jsonrpc\":\"2.0\",\"id\":1.5,\"method\":\"tags.list\"}");
        assertEquals(-32600L, ((Number) error(badId).get("code")).longValue());
        assertNull(((Map<?, ?>) badId).get("id"), "an invalid id is answered with id null");
        assertEquals("invalidRequest", type(v1.raw("{\"id\":1,\"method\":\"tags.list\"}")));
        assertEquals("invalidRequest", type(v1.raw("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"x\",\"extra\":1}")));
        Object unknown = v1.raw("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"notes.fly\"}");
        assertEquals(-32601L, ((Number) error(unknown).get("code")).longValue());
        assertEquals("invalidParams", type(v1.raw("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tags.list\","
                + "\"params\":[1]}")), "positional parameters");
        Map<?, ?> extra = v1.errorObject("tags.list", "{\"what\":1}");
        assertEquals(-32602L, ((Number) extra.get("code")).longValue());
        assertEquals("/what", ((Map<?, ?>) extra.get("data")).get("pointer"));
        assertEquals("invalidParams: id must be given.", v1.error("notes.get", "{}"));
        assertEquals("invalidParams", type(v1.reply("notes.get", "{\"id\":\"012\"}")), "ids are canonical");
        assertEquals("invalidParams", type(v1.reply("notes.get", "{\"id\":12}")), "ids are strings");
        assertEquals("invalidParams", type(v1.reply("operations.get",
                "{\"operationId\":\"x\",\"session\":\"s\"}")), "application methods take no session");
    }

    @Test
    void methodsKelmaCantDoSayWhy() throws Exception {
        Map<?, ?> error = v1.errorObject("collection.checkIntegrity", null);
        assertEquals(1006L, ((Number) error.get("code")).longValue());
        assertEquals("Kelma has no Check Database.", error.get("message"));
        assertEquals("collection.checkIntegrity", ((Map<?, ?>) error.get("data")).get("method"));
        assertTrue(v1.error("scheduling.repositionNewCards", "{}").startsWith("unsupportedCapability"));
    }

    @Test
    void aBatchAnswersItsRequestsButNotItsNotifications() throws Exception {
        List<?> replies = (List<?>) v1.raw("[{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tags.list\"},"
                + "{\"jsonrpc\":\"2.0\",\"method\":\"tags.add\",\"params\":{\"noteIds\":[],\"tags\":[\"x\"]}},"
                + "[{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tags.list\"}],"
                + "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"nope\"}]");
        assertEquals(3, replies.size());
        assertEquals(1L, ((Map<?, ?>) replies.get(0)).get("id"));
        assertEquals("invalidRequest", type(replies.get(1)), "a nested batch isn't run");
        assertEquals(4L, ((Map<?, ?>) replies.get(2)).get("id"));
        assertNull(v1.raw("{\"jsonrpc\":\"2.0\",\"method\":\"tags.list\"}"), "a notification gets no reply");
        assertEquals("invalidRequest", type(v1.raw("[]")));
        StringBuilder many = new StringBuilder("[");
        for (int i = 0; i <= V1Api.MAX_BATCH; i++) {
            many.append(i == 0 ? "" : ",").append("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tags.list\"}");
        }
        assertEquals("invalidRequest", type(v1.raw(many.append("]").toString())));
    }

    @Test
    void aSessionFromBeforeASwitchIsStale() throws Exception {
        String session = (String) v1.map("collection.get", null).get("session");
        assertEquals(List.of("animals"), v1.result("tags.list", "{\"session\":\"" + session + "\"}"));
        Map<?, ?> stale = v1.errorObject("tags.list", "{\"session\":\"kelma-other\"}");
        assertEquals(1005L, ((Number) stale.get("code")).longValue());
        assertEquals("staleSession", ((Map<?, ?>) stale.get("data")).get("type"));
    }

    @Test
    void describeListsEveryMethodAndTheLimits() throws Exception {
        Map<?, ?> description = v1.map("api.describe", null);
        assertEquals(1L, ((Number) description.get("apiMajor")).longValue());
        List<?> methods = (List<?>) description.get("methods");
        assertEquals(96 - 11, methods.size(), "every method but the 9 dropped and 2 not done yet");
        Map<?, ?> search = (Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) description.get("schema")).get("methods"))
                .get("notes.search");
        assertEquals(List.of("query"), search.get("required"));
        assertEquals(16L << 20, ((Number) ((Map<?, ?>) description.get("limits")).get("maxBodyBytes")).longValue());
    }

    @Test
    void executeRunsCommandsInOrderAndCarriesOnAfterAFailure() throws Exception {
        Map<?, ?> done = v1.finish("api.execute", "{\"commands\":["
                + "{\"method\":\"tags.add\",\"params\":{\"noteIds\":[" + V1Harness.id(Ids.of("hund")) + "],"
                + "\"tags\":[\"pets\"]}},"
                + "{\"method\":\"notes.get\",\"params\":{\"id\":\"999\"}},"
                + "{\"method\":\"decks.create\",\"params\":{\"name\":\"Animals\"}},"
                + "{\"method\":\"packages.export\",\"params\":{\"deck\":{\"name\":\"Animals\"},"
                + "\"path\":\"" + dir.resolve("a.apkg") + "\"}},"
                + "{\"method\":\"tags.list\"}]}");
        assertEquals("succeeded", done.get("state"));
        List<?> items = (List<?>) ((Map<?, ?>) done.get("result")).get("items");
        assertEquals(5, items.size());
        assertEquals("tags.add", ((Map<?, ?>) items.get(0)).get("method"));
        assertEquals("notFound", ((Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) items.get(1)).get("error")).get("data"))
                .get("type"));
        assertEquals(Map.of("path", dir.resolve("a.apkg").toString()), ((Map<?, ?>) items.get(3)).get("result"),
                "an operation inside runs to its result");
        assertEquals(List.of("animals", "pets"), ((Map<?, ?>) items.get(4)).get("result"));
        assertTrue(v1.error("api.execute", "{\"commands\":[{\"method\":\"api.execute\"}]}")
                .startsWith("invalidParams: api.execute can't run inside"));
        assertTrue(v1.error("api.execute", "{\"commands\":[{\"method\":\"tags.list\",\"x\":1}]}")
                .startsWith("invalidParams"));
    }

    @Test
    void operationsAreKeptAndCancelledOnlyBeforeTheyStart() throws Exception {
        assertEquals("notFound: No operation nope.", v1.error("operations.get", "{\"operationId\":\"nope\"}"));
        Map<?, ?> done = v1.finish("collection.sync", null);
        assertEquals("failed", done.get("state"), "no account is open");
        assertEquals(false, done.get("cancellable"));
        assertTrue(done.get("createdAt").toString().endsWith("Z"));
        assertEquals(Map.of("requested", false), v1.result("operations.cancel",
                "{\"operationId\":\"" + done.get("operationId") + "\"}"));
    }
}
