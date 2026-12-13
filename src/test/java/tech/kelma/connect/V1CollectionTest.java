package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.kelma.plugin.KelmaAccount;
import tech.kelma.plugin.KelmaReview;
import tech.kelma.plugin.KelmaReviewerState;

/** API v1's profiles, collection, review history and statistics. */
class V1CollectionTest {
    @TempDir
    Path dir;

    private V1Harness v1;
    private final KelmaAccount anna = new KelmaAccount("anna", "https://kelma.tech");
    private final KelmaAccount ben = new KelmaAccount("ben", "https://kelma.tech");
    private long hundCard;

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
        v1.accounts.accounts.addAll(List.of(anna, ben));
        v1.accounts.active = anna;
        v1.kelma.note("hund", "Hund", "dog", List.of());
        v1.kelma.note("katze", "Katze", "cat", List.of());
        hundCard = v1.kelma.notes.get("hund").getCardIds().get(0);
    }

    @AfterEach
    void tearDown() {
        v1.context.operations.close();
    }

    @Test
    void profilesAreTheAccountsOnThisDevice() throws Exception {
        assertEquals(List.of(Map.of("name", "anna"), Map.of("name", "ben")), v1.result("profiles.list", null));
        assertEquals(Map.of("name", "anna"), v1.result("profiles.getActive", null));
        Map<?, ?> collection = v1.map("collection.get", null);
        assertEquals("anna", collection.get("profile"));
        assertEquals("fsrs", collection.get("scheduler"));
        assertEquals(collection, v1.outcome("profiles.switch", "{\"name\":\"anna\"}"), "already open");
        assertTrue(v1.error("profiles.switch", "{\"name\":\"carl\"}").startsWith("notFound"));
    }

    @Test
    void aSwitchIsFinishedByTheNextKelmaConnect() throws Exception {
        String before = (String) v1.map("collection.get", null).get("session");
        String id = (String) v1.map("profiles.switch", "{\"name\":\"ben\"}").get("operationId");
        for (int i = 0; i < 400 && !v1.accounts.asked.contains("switch ben"); i++) {
            Thread.sleep(5);
        }
        assertTrue(v1.accounts.asked.contains("switch ben"));
        v1.context.operations.close();
        Thread.sleep(50);
        FakeAccounts accounts = new FakeAccounts();
        accounts.accounts.addAll(List.of(anna, ben));
        accounts.active = ben;
        V1Context context = new V1Context(new Lookups(new FakeKelma(), new Ids()), new FakeScreens(), accounts,
                v1.origins, v1.settings);
        V1Api api = V1Api.withEveryMethod(context);
        Map<?, ?> reply = (Map<?, ?>) api.reply(Json.parse("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":"
                + "\"operations.get\",\"params\":{\"operationId\":\"" + id + "\"}}"), null);
        Map<?, ?> operation = (Map<?, ?>) reply.get("result");
        assertEquals("succeeded", operation.get("state"), String.valueOf(reply));
        Map<?, ?> collection = (Map<?, ?>) operation.get("result");
        assertEquals("ben", collection.get("profile"));
        assertNotEquals(before, collection.get("session"));
        context.operations.close();
    }

    @Test
    void syncAndUndoSayWhyTheyCant() throws Exception {
        assertEquals(Map.of("collectionComplete", true, "mediaComplete", true), v1.outcome("collection.sync", null));
        v1.accounts.syncFailure = "The server can't be reached";
        assertEquals("ioError: The server can't be reached", v1.failure("collection.sync", null));
        v1.accounts.active = null;
        assertTrue(v1.failure("collection.sync", null).startsWith("authenticationRequired"));
        assertTrue(v1.failure("collection.undo", null).startsWith("invalidState"));
        v1.kelma.undone = "Edit note";
        assertEquals(Map.of("label", "Undo edit note", "changed", true), v1.outcome("collection.undo", null));
        assertEquals(2, v1.kelma.undos, "Kelma's Undo for plugins: KelmaConnect's own changes and answers");
    }

    @Test
    void historyIsPagedInIdOrder() throws Exception {
        for (int i = 1; i <= 3; i++) {
            v1.kelma.history.add(new KelmaReview(1000 + i, hundCard, i, 5000, i, 0, i == 3 ? "manual" : "review"));
        }
        Map<?, ?> first = v1.map("reviews.list", "{\"limit\":2}");
        List<?> items = (List<?>) first.get("items");
        assertEquals(2, items.size());
        Map<?, ?> review = (Map<?, ?>) items.get(0);
        assertEquals("1001", review.get("id"));
        assertEquals(String.valueOf(hundCard), review.get("cardId"));
        assertEquals("again", review.get("rating"));
        assertEquals("review", review.get("kind"));
        assertEquals("1970-01-01T00:00:01.001Z", review.get("answeredAt"));
        Map<?, ?> rest = v1.map("reviews.list", "{\"limit\":2,\"cursor\":\"" + first.get("nextCursor") + "\"}");
        assertEquals("manual", ((Map<?, ?>) ((List<?>) rest.get("items")).get(0)).get("kind"));
        assertEquals(2, ((List<?>) v1.map("reviews.list", "{\"includeManual\":false,\"deck\":{\"name\":"
                + "\"Japanese\"}}").get("items")).size());
        assertEquals(1, ((List<?>) v1.map("reviews.list", "{\"afterId\":\"1002\"}").get("items")).size());
        assertTrue(v1.error("reviews.list", "{\"cardIds\":[],\"deck\":{\"name\":\"Japanese\"}}")
                .startsWith("invalidParams"));
        assertEquals(Map.of("id", "1003"), v1.result("reviews.getLatestId", null));
        assertEquals(java.util.Collections.singletonMap("id", null), v1.result("reviews.getLatestId",
                "{\"deck\":{\"name\":\"Default\"}}"));
    }

    @Test
    void statisticsCountDaysAndCards() throws Exception {
        v1.kelma.reviewedDays.put("2026-08-09", 4);
        v1.kelma.reviewedDays.put("2026-08-10", 7);
        v1.kelma.reviewedDays.put("2026-08-08", 0);
        assertEquals(List.of(Map.of("day", "2026-08-10", "count", 7), Map.of("day", "2026-08-09", "count", 4)),
                v1.result("statistics.getReviewDays", null));
        Map<?, ?> today = v1.map("statistics.getToday", null);
        assertEquals(7, today.get("count"));
        assertEquals("2026-08-10", today.get("day"), "the learner's study day, from their day-start hour");
        assertEquals(V1Records.timestamp(1_786_417_200_000L), today.get("nextDayAt"));
        v1.kelma.setSuspended(List.of(hundCard), true);
        v1.kelma.history.add(new KelmaReview(1001, hundCard, 3, 4000, 3, 0, "review"));
        Map<?, ?> summary = v1.map("statistics.getSummary", "{\"deck\":{\"name\":\"Japanese\"}}");
        assertEquals(Map.of("cardCount", 2, "noteCount", 2, "reviewCount", 1, "reviewTimeMs", 4000L, "newCount", 0,
                "learningCount", 0, "reviewCardCount", 1, "suspendedCount", 1), summary);
    }
}
