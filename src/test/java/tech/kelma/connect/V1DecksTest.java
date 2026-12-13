package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** API v1's decks and deck presets. */
class V1DecksTest {
    @TempDir
    Path dir;

    private V1Harness v1;

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
        v1.kelma.note("hund", "Hund", "dog", List.of());
    }

    @AfterEach
    void tearDown() {
        v1.context.operations.close();
    }

    private static String deckId(String name) {
        return String.valueOf(Ids.of(name));
    }

    @Test
    void decksAreListedMadeAndRenamed() throws Exception {
        List<?> decks = (List<?>) v1.result("decks.list", null);
        assertEquals(Map.of("id", deckId("Default"), "name", "Default", "kind", "normal", "presetId",
                deckId("Default")), decks.get(0), "a deck with its own options is its own preset");
        assertEquals("Japanese", v1.map("decks.get", "{\"deck\":{\"id\":\"" + deckId("Japanese") + "\"}}")
                .get("name"));
        assertEquals("notFound: No deck \"japanese\".", v1.error("decks.get", "{\"deck\":{\"name\":\"japanese\"}}"));
        assertEquals("Japanese", v1.map("decks.create", "{\"name\":\"Japanese\"}").get("name"));
        assertEquals(2, v1.kelma.decks.size(), "an exact name returns the deck");
        assertTrue(v1.error("decks.create", "{\"name\":\"JAPANESE\"}").startsWith("conflict"));
        assertEquals("German::Nouns", v1.map("decks.create", "{\"name\":\"German::Nouns\"}").get("name"));
        Map<?, ?> renamed = v1.map("decks.update", "{\"deck\":{\"name\":\"Japanese\"},\"name\":\"Nihongo\"}");
        assertEquals(Map.of("id", deckId("Nihongo"), "name", "Nihongo", "kind", "normal", "presetId",
                deckId("Nihongo")), renamed);
        assertEquals("Nihongo", v1.kelma.cards.values().iterator().next().getDeck());
        assertTrue(v1.error("decks.update", "{\"deck\":{\"name\":\"Nihongo\"},\"name\":\"default\"}")
                .startsWith("conflict"));
    }

    @Test
    void decksAreDeletedOnlyWithTheirCardsAcknowledged() throws Exception {
        assertTrue(v1.error("decks.delete", "{\"decks\":[{\"name\":\"Default\"}],\"deleteCards\":false}")
                .startsWith("invalidParams"));
        List<?> items = (List<?>) v1.map("decks.delete", "{\"decks\":[{\"name\":\"Default\"},{\"name\":\"Nope\"}],"
                + "\"deleteCards\":true}").get("items");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) items.get(0)).get("result"));
        assertTrue(((Map<?, ?>) items.get(1)).containsKey("error"));
        assertEquals(List.of("Japanese"), v1.kelma.decks);
    }

    @Test
    void countsLeaveOutSubdecksWhenAsked() throws Exception {
        Map<?, ?> counts = v1.map("decks.getCounts", "{\"deck\":{\"name\":\"Japanese\"}}");
        assertEquals(Map.of("deckId", deckId("Japanese"), "new", 0, "learning", 0, "review", 1, "total", 1),
                counts);
        v1.kelma.decks.add("Japanese::Kanji");
        v1.kelma.moveCards(v1.kelma.notes.get("hund").getCardIds(), "Japanese::Kanji");
        Map<?, ?> alone = v1.map("decks.getCounts", "{\"deck\":{\"name\":\"Japanese\"},\"includeChildren\":false}");
        assertEquals(0, alone.get("total"));
    }

    @Test
    void presetsAreKelmasPresetsAndDecksOwnOptions() throws Exception {
        Map<?, ?> made = v1.map("deckPresets.create", "{\"name\":\"Daily\"}");
        String daily = (String) made.get("id");
        assertEquals("Daily", made.get("name"));
        assertEquals(20, ((Map<?, ?>) made.get("settings")).get("newPerDay"));
        assertTrue(v1.error("deckPresets.create", "{\"name\":\"daily\"}").startsWith("conflict"));
        Map<?, ?> clone = v1.map("deckPresets.create", "{\"name\":\"Copy\",\"cloneFrom\":{\"name\":\"Japanese\"}}");
        assertEquals("Copy", clone.get("name"));
        List<?> listed = (List<?>) v1.result("deckPresets.list", null);
        assertEquals(List.of("Daily", "Copy", "Default", "Japanese"), listed.stream()
                .map(each -> ((Map<?, ?>) each).get("name")).toList());

        Map<?, ?> updated = (Map<?, ?>) v1.outcome("deckPresets.update", "{\"preset\":{\"id\":\"" + daily + "\"},"
                + "\"name\":\"Every day\",\"settings\":{\"newPerDay\":5,\"learnStepsMinutes\":[1,10,60],"
                + "\"newSortOrder\":\"template\"}}");
        assertEquals("Every day", updated.get("name"));
        assertEquals(5, ((Map<?, ?>) updated.get("settings")).get("newPerDay"));
        assertEquals(List.of(1, 10, 60), ((Map<?, ?>) updated.get("settings")).get("learnStepsMinutes"));
        assertTrue(v1.error("deckPresets.update", "{\"preset\":{\"id\":\"" + daily + "\"},\"settings\":"
                + "{\"newPerDay\":-1}}").startsWith("invalidParams"));
        assertTrue(v1.error("deckPresets.update", "{\"preset\":{\"id\":\"" + daily + "\"},\"settings\":"
                + "{\"colour\":1}}").startsWith("invalidParams: Unknown setting"));
        assertTrue(v1.error("deckPresets.update", "{\"preset\":{\"id\":\"" + daily + "\"}}")
                .startsWith("invalidParams"));
        Map<?, ?> own = (Map<?, ?>) v1.outcome("deckPresets.update", "{\"preset\":{\"name\":\"Japanese\"},"
                + "\"settings\":{\"reviewsPerDay\":50}}");
        assertEquals(50, ((Map<?, ?>) own.get("settings")).get("reviewsPerDay"));
    }

    @Test
    void presetsAreAssignedAndDeletedWithAReplacement() throws Exception {
        String daily = (String) v1.map("deckPresets.create", "{\"name\":\"Daily\"}").get("id");
        String weekly = (String) v1.map("deckPresets.create", "{\"name\":\"Weekly\"}").get("id");
        Map<?, ?> assigned = (Map<?, ?>) v1.outcome("deckPresets.assign", "{\"decks\":[{\"name\":\"Japanese\"},"
                + "{\"name\":\"Nope\"}],\"preset\":{\"id\":\"" + daily + "\"}}");
        List<?> items = (List<?>) assigned.get("items");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) items.get(0)).get("result"));
        assertTrue(((Map<?, ?>) items.get(1)).containsKey("error"));
        assertEquals(daily, ((Map<?, ?>) v1.map("decks.get", "{\"deck\":{\"name\":\"Japanese\"}}")).get("presetId"));
        Map<?, ?> shared = (Map<?, ?>) v1.outcome("deckPresets.assign", "{\"decks\":[{\"name\":\"Japanese\"}],"
                + "\"preset\":{\"name\":\"Default\"}}");
        assertEquals("invalidState", ((Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) ((List<?>) shared.get("items")).get(0))
                .get("error")).get("data")).get("type"), "a deck's own options aren't shared");

        assertTrue(v1.error("deckPresets.delete", "{\"preset\":{\"id\":\"" + daily + "\"}}").startsWith("conflict"),
                "in use without a replacement");
        assertEquals(Map.of("changed", true), v1.outcome("deckPresets.delete", "{\"preset\":{\"id\":\"" + daily
                + "\"},\"replacement\":{\"id\":\"" + weekly + "\"}}"));
        assertEquals("preset-2", v1.kelma.assigned.get("Japanese"));
        assertTrue(v1.error("deckPresets.delete", "{\"preset\":{\"name\":\"Default\"}}").startsWith("conflict"));
    }
}
