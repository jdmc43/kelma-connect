package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The note, card, deck, review, media and note-type actions beyond asbplayer's, as Anki-Connect's guide has them. */
class MoreActionsTest {
    @TempDir
    Path dir;

    private FakeKelma kelma;
    private final FakeScreens screens = new FakeScreens();
    private LegacyApi api;
    private long hund;
    private long hundCard;

    @BeforeEach
    void setUp() throws Exception {
        Settings settings = Settings.load(dir.resolve("config.json"));
        kelma = new FakeKelma();
        api = new LegacyApi(settings, new Origins(settings, origin -> Origins.NOT_NOW));
        CollectionActions.registerAll(api, kelma, screens, new FakeAccounts());
        kelma.note("hund", "Hund", "dog", List.of("animals", "German"));
        kelma.note("katze", "Katze", "cat", List.of("animals"));
        hund = Ids.of("hund");
        hundCard = kelma.notes.get("hund").getCardIds().get(0);
    }

    private Map<?, ?> reply(String action, String params) throws Exception {
        String request = "{\"action\":\"" + action + "\",\"version\":6,\"params\":" + params + "}";
        return (Map<?, ?>) api.reply(Json.parse(request), null);
    }

    private Object result(String action, String params) throws Exception {
        Map<?, ?> envelope = reply(action, params);
        assertEquals(null, envelope.get("error"), action + ": " + envelope.get("error"));
        return envelope.get("result");
    }

    private String error(String action, String params) throws Exception {
        return (String) reply(action, params).get("error");
    }

    private static String note(String front) {
        return "{\"deckName\":\"Japanese\",\"modelName\":\"Basic\",\"fields\":{\"Front\":\"" + front + "\"}}";
    }

    @Test
    void notesAreCheckedAddedTogetherOrNotAtAll() throws Exception {
        kelma.search = query -> query.contains("Front:Hund") ? List.of("hund") : List.of();
        assertEquals(true, result("canAddNote", "{\"note\":" + note("Maus") + "}"));
        assertEquals(Map.of("canAdd", false, "error", "cannot create note because it is a duplicate"),
                result("canAddNoteWithErrorDetail", "{\"note\":" + note("Hund") + "}"));
        assertEquals(List.of(true, false),
                result("canAddNotes", "{\"notes\":[" + note("Maus") + "," + note("Hund") + "]}"));
        assertEquals("[None, 'cannot create note because it is a duplicate']",
                error("addNotes", "{\"notes\":[" + note("Vogel") + "," + note("Vogel") + "]}"),
                "a repeat in the batch");
        int before = kelma.notes.size();
        List<?> added = (List<?>) result("addNotes", "{\"notes\":[" + note("Vogel") + "," + note("Fisch") + "]}");
        assertEquals(2, added.size());
        assertEquals(before + 2, kelma.notes.size());
        assertEquals(List.of(hund), result("cardsToNotes", "{\"cards\":[" + hundCard + "," + hundCard + "]}"));
    }

    @Test
    void notesAndTheirTagsAreUpdated() throws Exception {
        result("updateNote", "{\"note\":{\"id\":" + hund + ",\"fields\":{\"Back\":\"hound\"},\"tags\":[\"pets\"]}}");
        assertEquals("hound", kelma.notes.get("hund").getFields().get("Back"));
        assertEquals(List.of("pets"), result("getNoteTags", "{\"note\":" + hund + "}"));
        result("updateNoteTags", "{\"note\":" + hund + ",\"tags\":\"a b\"}");
        assertEquals(List.of("a", "b"), kelma.notes.get("hund").getTags());
        result("removeTags", "{\"notes\":[" + hund + "],\"tags\":\"A\"}");
        assertEquals(List.of("b"), kelma.notes.get("hund").getTags());
        result("replaceTagsInAllNotes", "{\"tag_to_replace\":\"animals\",\"replace_with_tag\":\"tiere\"}");
        assertEquals(List.of("b", "tiere"), result("getTags", "{}"));
        result("deleteNotes", "{\"notes\":[" + hund + "]}");
        assertTrue(!kelma.notes.containsKey("hund"));
    }

    @Test
    void cardsAreSuspendedAnsweredAndRescheduled() throws Exception {
        assertEquals(true, result("suspend", "{\"cards\":[" + hundCard + "]}"));
        assertEquals(false, result("suspend", "{\"cards\":[" + hundCard + "]}"), "nothing changed the second time");
        assertEquals(true, result("suspended", "{\"card\":" + hundCard + "}"));
        result("unsuspend", "{\"cards\":[" + hundCard + "]}");
        assertEquals(false, result("suspended", "{\"card\":" + hundCard + "}"));

        assertEquals("ease must be between 1 and 4", error("answerCards", "{\"answers\":[{\"cardId\":" + hundCard
                + ",\"ease\":3},{\"cardId\":" + hundCard + ",\"ease\":5}]}"));
        assertTrue(kelma.history.isEmpty(), "nothing answered when one ease is wrong");
        assertEquals(List.of(true, false), result("answerCards",
                "{\"answers\":[{\"cardId\":" + hundCard + ",\"ease\":3},"
                + "{\"cardId\":7,\"ease\":3}]}"));
        assertEquals(List.of(6L), result("getIntervals", "{\"cards\":[" + hundCard + "]}"));
        assertEquals(List.of(List.of(6L)), result("getIntervals", "{\"cards\":[" + hundCard + "],\"complete\":true}"));
        result("relearnCards", "{\"cards\":[" + hundCard + "]}");
        assertEquals(1, kelma.history.get(1).getAnswer(), "a real Forgot");
        assertEquals(List.of(-600L), result("getIntervals", "{\"cards\":[" + hundCard + "]}"),
                "a relearning step, in negative seconds as Anki gives it");
        assertTrue(error("relearnCards", "{\"cards\":[" + hundCard + "]}").contains("not in review"));
        result("forgetCards", "{\"cards\":[" + hundCard + "]}");
        assertEquals("new", kelma.cards.get(hundCard).getPhase());

        assertEquals(true, result("setDueDate", "{\"cards\":[" + hundCard + "],\"days\":\"3!\"}"));
        assertEquals(kelma.now + 3 * 86_400_000L, kelma.cards.get(hundCard).getDueAtMillis());
        result("setDueDate", "{\"cards\":[" + hundCard + "],\"days\":\"2-4\"}");
        long due = kelma.cards.get(hundCard).getDueAtMillis() - kelma.now;
        assertTrue(due >= 2 * 86_400_000L && due <= 4 * 86_400_000L, "a day in the range");
        assertTrue(error("setDueDate", "{\"cards\":[1],\"days\":\"soon\"}").startsWith("Invalid days"));
        long katzeCard = kelma.notes.get("katze").getCardIds().get(0);
        result("forgetCards", "{\"cards\":[" + hundCard + "]}");
        assertEquals(List.of(true, true), result("areDue", "{\"cards\":[" + hundCard + "," + katzeCard + "]}"),
                "a new card, and one whose due day has passed");
        result("setDueDate", "{\"cards\":[" + katzeCard + "],\"days\":\"20000\"}");
        assertEquals(Arrays.asList(false), result("areDue", "{\"cards\":[" + katzeCard + "]}"));
        assertEquals("list index out of range", error("areDue", "{\"cards\":[7]}"));
    }

    @Test
    void decksAreNamedMovedAndDeleted() throws Exception {
        assertEquals(Map.of("Default", Ids.of("Default"), "Japanese", Ids.of("Japanese")),
                result("deckNamesAndIds", "{}"));
        assertEquals("Japanese", result("deckNameFromId", "{\"deckId\":" + Ids.of("Japanese") + "}"));
        assertEquals(Map.of("Japanese", List.of(hundCard)), result("getDecks", "{\"cards\":[" + hundCard + "]}"));
        result("changeDeck", "{\"cards\":[" + hundCard + "],\"deck\":\"Default\"}");
        assertEquals("Default", kelma.cards.get(hundCard).getDeck());
        assertTrue(error("deleteDecks", "{\"decks\":[\"Default\"]}").contains("without deleting cards"));
        result("deleteDecks", "{\"decks\":[\"Default\"],\"cardsToo\":true}");
        assertEquals(List.of("Japanese"), result("deckNames", "{}"));
    }

    @Test
    void reviewsMediaAndCardsInfoShowWhatKelmaKnows() throws Exception {
        result("answerCards", "{\"answers\":[{\"cardId\":" + hundCard + ",\"ease\":4}]}");
        long reviewId = kelma.history.get(0).getId();
        assertEquals(List.of(List.of(reviewId, hundCard, -1, 4, 8, 9, 0, 0L, 1)),
                result("cardReviews", "{\"deck\":\"Japanese\",\"startID\":0}"));
        assertEquals(reviewId, result("getLatestReviewID", "{\"deck\":\"Japanese\"}"));
        Map<?, ?> history = (Map<?, ?>) result("getReviewsOfCards", "{\"cards\":[" + hundCard + "]}");
        assertEquals(4, ((Map<?, ?>) ((List<?>) history.get(String.valueOf(hundCard))).get(0)).get("ease"));

        kelma.media.put("hund.mp3", "abc".getBytes(StandardCharsets.UTF_8));
        assertEquals(Base64.getEncoder().encodeToString("abc".getBytes(StandardCharsets.UTF_8)),
                result("retrieveMediaFile", "{\"filename\":\"hund.mp3\"}"));
        assertEquals(false, result("retrieveMediaFile", "{\"filename\":\"none.mp3\"}"));
        assertEquals(List.of("hund.mp3"), result("getMediaFilesNames", "{\"pattern\":\"h*.mp?\"}"));

        Map<?, ?> info = (Map<?, ?>) ((List<?>) result("cardsInfo", "{\"cards\":[" + hundCard + "]}")).get(0);
        assertEquals("Hund", info.get("question"));
        assertEquals("Hund\n\n<hr id=answer>\n\ndog", info.get("answer"));
        assertEquals(".card {}", info.get("css"));
        assertEquals(4, ((List<?>) info.get("nextReviews")).size());
    }

    @Test
    void noteTypesAreReadAsAnkiConnectShowsThem() throws Exception {
        assertEquals(Map.of("Basic", 1L), result("modelNamesAndIds", "{}"));
        assertEquals("Basic", result("modelNameFromId", "{\"modelId\":1}"));
        List<?> byId = (List<?>) result("findModelsById", "{\"modelIds\":[1]}");
        assertEquals("Basic", ((Map<?, ?>) byId.get(0)).get("name"));
        assertEquals("model was not found: Nope", error("findModelsByName", "{\"modelNames\":[\"Nope\"]}"));
        assertEquals(Map.of("Card 1", Map.of("Front", "{{Front}}", "Back", "{{FrontSide}}<hr id=answer>{{Back}}")),
                result("modelTemplates", "{\"modelName\":\"Basic\"}"));
        assertEquals(Map.of("css", ".card {}"), result("modelStyling", "{\"modelName\":\"Basic\"}"));
        assertEquals(Map.of("Card 1", List.of(List.of("Front"), List.of("Back"))),
                result("modelFieldsOnTemplates", "{\"modelName\":\"Basic\"}"));
    }
}
