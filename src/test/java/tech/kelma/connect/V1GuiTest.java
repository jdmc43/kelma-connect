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
import tech.kelma.plugin.KelmaReviewerState;

/** API v1's browser, editors, reviewer and application, over Kelma's screens. */
class V1GuiTest {
    @TempDir
    Path dir;

    private V1Harness v1;
    private long hundCard;

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
        v1.kelma.note("hund", "Hund", "dog", List.of("animals"));
        hundCard = v1.kelma.notes.get("hund").getCardIds().get(0);
    }

    @AfterEach
    void tearDown() {
        v1.context.operations.close();
    }

    @Test
    void browseOpensSearchesSortsAndSelectsCards() throws Exception {
        assertEquals(Map.of("open", false, "selectedNoteIds", List.of(), "selectedCardIds", List.of()),
                v1.result("browser.getSelection", null));
        assertTrue(v1.failure("browser.select", "{\"cardIds\":[\"" + hundCard + "\"]}").startsWith("invalidState"));
        Map<?, ?> opened = (Map<?, ?>) v1.outcome("browser.open", "{\"query\":\"deck:Japanese\"}");
        assertEquals(true, opened.get("open"));
        assertEquals(List.of("deck:Japanese"), v1.screens.browsed);
        v1.kelma.note("katze", "Katze", "cat", List.of());
        long katzeCard = v1.kelma.notes.get("katze").getCardIds().get(0);
        Map<?, ?> selected = (Map<?, ?>) v1.outcome("browser.select", "{\"noteIds\":[\"" + Ids.of("hund") + "\",\""
                + Ids.of("katze") + "\"]}");
        assertEquals(List.of(String.valueOf(hundCard), String.valueOf(katzeCard)), selected.get("selectedCardIds"));
        assertEquals(List.of(String.valueOf(Ids.of("hund")), String.valueOf(Ids.of("katze"))),
                selected.get("selectedNoteIds"));
        assertTrue(v1.screens.asked.contains("select [" + hundCard + ", " + katzeCard + "]"));
        assertTrue(v1.error("browser.select", "{\"cardIds\":[],\"noteIds\":[]}").startsWith("invalidParams"));
        v1.outcome("browser.open", "{\"sort\":{\"column\":\"cardDue\",\"direction\":\"descending\"}}");
        assertTrue(v1.screens.asked.contains("sort due descending"));
        assertTrue(v1.error("browser.open", "{\"sort\":{\"column\":\"cardEase\",\"direction\":\"ascending\"}}")
                .startsWith("invalidParams: Kelma's Browse sorts by"));
    }

    @Test
    void editorsOpenNotesAndFillTheAddDraft() throws Exception {
        Map<?, ?> note = (Map<?, ?>) v1.outcome("editors.openNote", "{\"noteId\":\"" + Ids.of("hund") + "\"}");
        assertEquals("note", note.get("kind"));
        assertEquals(Map.of("Front", "Hund", "Back", "dog"), note.get("fields"));
        assertEquals("Japanese", ((Map<?, ?>) note.get("deck")).get("name"));
        assertTrue(v1.screens.asked.contains("edit hund"));

        Map<?, ?> add = (Map<?, ?>) v1.outcome("editors.openAdd", "{\"note\":{\"noteType\":{\"name\":\"Basic\"},"
                + "\"deck\":{\"name\":\"Default\"},\"fields\":{\"Front\":\"Maus\"},\"tags\":[\"a\"]}}");
        assertEquals("add", add.get("kind"));
        assertEquals(null, add.get("noteId"));
        assertEquals(Map.of("Front", "Maus", "Back", ""), add.get("fields"));
        assertEquals("Default", v1.screens.addScreens.get(0).getDeck());
        String editor = (String) add.get("id");
        assertEquals("add", editor);
        Map<?, ?> appended = (Map<?, ?>) v1.outcome("editors.updateDraft", "{\"editorId\":\"" + editor + "\","
                + "\"mode\":\"append\",\"patch\":{\"fields\":{\"Front\":\"!\"},\"tags\":[\"b\",\"a\"]}}");
        assertEquals(Map.of("Front", "Maus!", "Back", ""), appended.get("fields"));
        assertEquals(List.of("a", "b"), appended.get("tags"));
        assertTrue(v1.screens.asked.contains("append {Front=!}"));
        Map<?, ?> replaced = (Map<?, ?>) v1.outcome("editors.updateDraft", "{\"editorId\":\"" + editor + "\","
                + "\"patch\":{\"fields\":{\"Back\":\"mouse\"}}}");
        assertEquals(Map.of("Front", "Maus!", "Back", "mouse"), replaced.get("fields"));
        assertTrue(v1.error("editors.updateDraft", "{\"editorId\":\"" + editor + "\",\"patch\":{\"fields\":"
                + "{\"Extra\":\"x\"}}}").startsWith("invalidParams"), "a bad field leaves the draft alone");
        assertTrue(v1.error("editors.updateDraft", "{\"editorId\":\"add-9\",\"patch\":{}}").startsWith("notFound"));
        v1.screens.draft = new tech.kelma.plugin.KelmaNewNote("Japanese", 1L, Map.of("Front", "typed"), List.of());
        Map<?, ?> typed = (Map<?, ?>) v1.outcome("editors.openAdd", null);
        assertEquals(Map.of("Front", "typed", "Back", ""), typed.get("fields"), "what the learner typed shows");
        v1.screens.screen = "decks";
        assertTrue(v1.error("editors.updateDraft", "{\"editorId\":\"add\",\"patch\":{}}").startsWith("notFound"));
    }

    @Test
    void theReviewerIsDrivenWithItsStateToken() throws Exception {
        Map<?, ?> idle = v1.map("reviewer.get", null);
        assertEquals(Map.of("active", false, "card", "none", "answers", List.of()), Map.of("active",
                idle.get("active"), "card", idle.get("side"), "answers", idle.get("answers")));
        v1.screens.reviewer = new KelmaReviewerState("Japanese", hundCard, false, false);
        Map<?, ?> question = v1.map("reviewer.get", null);
        assertEquals("question", question.get("side"));
        assertEquals("Hund", ((Map<?, ?>) question.get("rendered")).get("questionHtml"));
        assertEquals(4, ((List<?>) question.get("answers")).size());
        String token = (String) question.get("stateToken");
        assertEquals("conflict", v1.error("reviewer.showAnswer", "{\"stateToken\":\"old\"}").split(":")[0]);
        assertEquals(Map.of("changed", true), v1.result("reviewer.showAnswer", "{\"stateToken\":\"" + token + "\"}"));
        assertTrue(v1.failure("reviewer.answer", "{\"stateToken\":\"" + token + "\",\"rating\":\"good\"}")
                .startsWith("invalidState: Show the answer"), "the fake reviewer still shows the question");
        v1.screens.reviewer = new KelmaReviewerState("Japanese", hundCard, true, false);
        String answerToken = (String) v1.map("reviewer.get", null).get("stateToken");
        assertTrue(!answerToken.equals(token), "the token covers the side shown");
        assertEquals(Map.of("changed", true), v1.result("reviewer.playAudio", "{\"stateToken\":\"" + answerToken
                + "\"}"));
        assertEquals(Map.of("changed", true), v1.result("reviewer.startTimer", "{\"stateToken\":\"" + answerToken
                + "\"}"));
        Map<?, ?> answered = (Map<?, ?>) v1.outcome("reviewer.answer", "{\"stateToken\":\"" + answerToken
                + "\",\"rating\":\"easy\"}");
        assertEquals(String.valueOf(hundCard), answered.get("cardId"));
        assertTrue(v1.screens.asked.contains("answered 4"));
    }

    @Test
    void theApplicationNavigatesImportsAndExits() throws Exception {
        assertEquals(Map.of("changed", false), v1.outcome("application.navigate", "{\"view\":\"deckBrowser\"}"));
        assertEquals(Map.of("changed", true), v1.outcome("application.navigate", "{\"view\":\"review\",\"deck\":"
                + "{\"name\":\"Japanese\"}}"));
        assertTrue(v1.screens.asked.contains("study Japanese"));
        assertEquals("Japanese", v1.context.openedDeck);
        assertTrue(v1.error("application.navigate", "{\"view\":\"review\"}").startsWith("invalidParams"));
        assertTrue(v1.error("application.navigate", "{\"view\":\"deckBrowser\",\"deck\":{\"name\":\"Japanese\"}}")
                .startsWith("invalidParams"));
        assertEquals(Map.of("completed", false), v1.outcome("application.importFile", "{\"path\":\"/tmp/a.apkg\"}"));
        assertTrue(v1.screens.asked.contains("import /tmp/a.apkg"));
        assertEquals(Map.of("accepted", true), v1.result("application.exit", null));
    }
}
