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
import tech.kelma.plugin.KelmaReviewerState;

/** API v1's cards and scheduling. */
class V1CardsTest {
    @TempDir
    Path dir;

    private V1Harness v1;
    private long hundCard;
    private String card;

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
        v1.kelma.note("hund", "Hund", "dog", List.of());
        v1.kelma.note("katze", "Katze", "cat", List.of());
        hundCard = v1.kelma.notes.get("hund").getCardIds().get(0);
        card = V1Harness.id(hundCard);
    }

    @AfterEach
    void tearDown() {
        v1.context.operations.close();
    }

    @Test
    void aCardShowsItsDeckAndFsrsScheduling() throws Exception {
        Map<?, ?> read = v1.map("cards.get", "{\"id\":" + card + "}");
        assertEquals(String.valueOf(hundCard), read.get("id"));
        assertEquals(String.valueOf(Ids.of("hund")), read.get("noteId"));
        assertEquals(Map.of("id", String.valueOf(Ids.of("Japanese")), "name", "Japanese"), read.get("deck"));
        assertEquals(null, read.get("homeDeck"));
        Map<?, ?> scheduling = (Map<?, ?>) read.get("scheduling");
        assertEquals("review", scheduling.get("type"));
        assertEquals("review", scheduling.get("queue"));
        assertEquals(Map.of("kind", "timestamp", "at", "2023-11-17T22:13:20Z"), scheduling.get("due"));
        assertEquals(Map.of("difficulty", 4.2, "stabilityDays", 12.5), scheduling.get("fsrsMemory"));
        assertEquals(0.9, scheduling.get("desiredRetention"));
        assertEquals(0L, ((Number) scheduling.get("sm2EasePermille")).longValue());
        List<?> items = (List<?>) v1.map("cards.getMany", "{\"ids\":[" + card + ",\"77\"]}").get("items");
        assertTrue(((Map<?, ?>) items.get(1)).containsKey("error"));
        Map<?, ?> rendered = v1.map("cards.render", "{\"id\":" + card + "}");
        assertEquals(Map.of("cardId", String.valueOf(hundCard), "questionHtml", "Hund", "answerHtml", "dog",
                "css", ".card {}"), rendered);
    }

    @Test
    void cardsAreSearchedMovedSuspendedAndFlagged() throws Exception {
        Map<?, ?> page = v1.map("cards.search", "{\"query\":\"\",\"limit\":1,"
                + "\"sort\":{\"column\":\"noteFld\",\"direction\":\"ascending\"}}");
        assertEquals(List.of(String.valueOf(hundCard)), page.get("ids"));
        assertTrue(page.get("nextCursor") instanceof String);
        assertTrue(v1.error("cards.move", "{\"ids\":[" + card + "],\"deck\":{\"name\":\"Nope\"}}")
                .startsWith("notFound"), "the deck must exist");
        List<?> moved = (List<?>) v1.map("cards.move", "{\"ids\":[" + card + "],\"deck\":{\"name\":\"Default\"}}")
                .get("items");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) moved.get(0)).get("result"));
        assertEquals("Default", v1.kelma.cards.get(hundCard).getDeck());
        List<?> suspended = (List<?>) v1.map("cards.setSuspended", "{\"ids\":[" + card + "," + card + "],"
                + "\"suspended\":true}").get("items");
        assertEquals(((Map<?, ?>) suspended.get(0)).get("result"), ((Map<?, ?>) suspended.get(1)).get("result"),
                "a repeated id is done once and its result repeated");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) suspended.get(1)).get("result"));
        assertEquals("suspended", ((Map<?, ?>) v1.map("scheduling.get", "{\"cardId\":" + card + "}")).get("queue"));
        assertEquals(Map.of("changed", true), ((Map<?, ?>) ((List<?>) v1.map("cards.setFlags",
                "{\"ids\":[" + card + "],\"flag\":3}").get("items")).get(0)).get("result"));
        assertEquals(3, v1.kelma.cards.get(hundCard).getFlag());
        assertTrue(v1.error("cards.setFlags", "{\"ids\":[" + card + "],\"flag\":8}").startsWith("invalidParams"));
    }

    @Test
    void anAnswerNeedsTheTokenItsPredictionGave() throws Exception {
        Map<?, ?> predicted = v1.map("scheduling.predict", "{\"cardId\":" + card + "}");
        assertEquals("scheduler", predicted.get("source"));
        List<?> answers = (List<?>) predicted.get("answers");
        assertEquals(Map.of("rating", "again", "label", "<1m", "interval", Map.of("value", 0L, "unit", "seconds")),
                normalize((Map<?, ?>) answers.get(0)));
        assertEquals(Map.of("value", 4L, "unit", "days"), normalize((Map<?, ?>) ((Map<?, ?>) answers.get(3))
                .get("interval")));
        String token = (String) predicted.get("stateToken");
        assertEquals("conflict", v1.error("scheduling.answer", "{\"cardId\":" + card + ",\"rating\":\"good\","
                + "\"stateToken\":\"stale\"}").split(":")[0]);
        Map<?, ?> answered = v1.map("scheduling.answer", "{\"cardId\":" + card + ",\"rating\":\"good\","
                + "\"stateToken\":\"" + token + "\",\"elapsedMs\":120000}");
        assertEquals(String.valueOf(v1.kelma.now), answered.get("reviewId"));
        assertEquals(60_000L, v1.kelma.history.get(0).getTakenMillis(), "capped at the deck's answer limit");
        assertEquals(3, v1.kelma.history.get(0).getAnswer());
        assertEquals("conflict", v1.error("scheduling.answer", "{\"cardId\":" + card + ",\"rating\":\"good\","
                + "\"stateToken\":\"" + token + "\"}").split(":")[0], "a token answers once");
        assertNotEquals(token, v1.map("scheduling.predict", "{\"cardId\":" + card + "}").get("stateToken"));
        v1.kelma.setSuspended(List.of(hundCard), true);
        assertEquals("invalidState: The card is suspended.", v1.error("scheduling.predict",
                "{\"cardId\":" + card + "}"));
    }

    private static Map<Object, Object> normalize(Map<?, ?> map) {
        Map<Object, Object> copy = new java.util.LinkedHashMap<>();
        map.forEach((key, value) -> copy.put(key, value instanceof Integer number ? (Object) number.longValue()
                : value instanceof Map<?, ?> inner ? normalize(inner) : value));
        return copy;
    }

    @Test
    void answeringManyChecksEachAnswer() throws Exception {
        long katze = v1.kelma.notes.get("katze").getCardIds().get(0);
        String token = (String) v1.map("scheduling.predict", "{\"cardId\":\"" + katze + "\"}").get("stateToken");
        List<?> items = (List<?>) v1.map("scheduling.answerMany", "{\"answers\":["
                + "{\"cardId\":\"" + katze + "\",\"rating\":\"easy\",\"stateToken\":\"" + token + "\"},"
                + "{\"cardId\":" + card + ",\"rating\":\"easy\",\"stateToken\":\"x\"}]}").get("items");
        assertTrue(((Map<?, ?>) items.get(0)).containsKey("result"));
        assertTrue(((Map<?, ?>) items.get(1)).containsKey("error"));
        assertTrue(v1.error("scheduling.answerMany", "{\"answers\":[{\"cardId\":" + card + ",\"rating\":\"ok\","
                + "\"stateToken\":\"x\"}]}").startsWith("invalidParams"), "a bad shape fails the whole request");
    }

    @Test
    void dueEligibilityFollowsTheCardsQueue() throws Exception {
        v1.kelma.setDueDate(List.of(hundCard), -1);
        assertEquals(Map.of("cardId", String.valueOf(hundCard), "dueNow", true, "available", true, "learnAhead",
                false), v1.map("scheduling.getDue", "{\"cardId\":" + card + "}"));
        v1.kelma.reset(List.of(hundCard));
        assertEquals(Map.of("cardId", String.valueOf(hundCard), "dueNow", false, "available", true, "learnAhead",
                false), v1.map("scheduling.getDue", "{\"cardId\":" + card + "}"));
        v1.kelma.setBuried(List.of(hundCard), true);
        assertEquals(false, v1.map("scheduling.getDue", "{\"cardId\":" + card + "}").get("available"));
    }

    @Test
    void theQueueIsTheStudiedDecks() throws Exception {
        assertTrue(v1.error("scheduling.getQueue", null).startsWith("invalidState"));
        v1.screens.reviewer = new KelmaReviewerState("Japanese", hundCard, false, false);
        Map<?, ?> queue = v1.map("scheduling.getQueue", "{\"fetchLimit\":5}");
        assertEquals(2, ((List<?>) queue.get("cards")).size());
        assertEquals(Map.of("cardId", String.valueOf(hundCard), "queue", "review"),
                ((List<?>) queue.get("cards")).get(0));
        assertEquals(2L, ((Number) queue.get("reviewCount")).longValue());
    }

    @Test
    void cardsAreResetAndGivenDueDates() throws Exception {
        List<?> reset = (List<?>) v1.map("scheduling.reset", "{\"cardIds\":[" + card + "]}").get("items");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) reset.get(0)).get("result"));
        assertEquals("new", v1.kelma.cards.get(hundCard).getPhase());
        List<?> again = (List<?>) v1.map("scheduling.reset", "{\"cardIds\":[" + card + "]}").get("items");
        assertEquals(Map.of("changed", false), ((Map<?, ?>) again.get(0)).get("result"));
        List<?> due = (List<?>) v1.map("scheduling.setDueDate", "{\"cardIds\":[" + card + "],\"days\":\"3!\"}")
                .get("items");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) due.get(0)).get("result"));
        assertEquals(v1.kelma.now + 3 * 86_400_000L, v1.kelma.cards.get(hundCard).getDueAtMillis());
        List<?> soon = (List<?>) v1.map("scheduling.setDueDate", "{\"cardIds\":[" + card + "],\"days\":\"soon\"}")
                .get("items");
        Map<?, ?> error = (Map<?, ?>) ((Map<?, ?>) soon.get(0)).get("error");
        assertEquals("invalidParams", ((Map<?, ?>) error.get("data")).get("type"));
    }
}
