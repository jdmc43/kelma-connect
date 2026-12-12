package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.kelma.plugin.KelmaReviewerState;

/** Anki-Connect's graphical actions, carried out by Kelma's screens, as Anki-Connect's guide has them. */
class GuiActionsTest {
    @TempDir
    Path dir;

    private final FakeScreens screens = new FakeScreens();
    private FakeKelma kelma;
    private LegacyApi api;
    private long hund;
    private long hundCard;

    @BeforeEach
    void setUp() throws Exception {
        Settings settings = Settings.load(dir.resolve("config.json"));
        kelma = new FakeKelma();
        api = new LegacyApi(settings, new Origins(settings, origin -> Origins.NOT_NOW));
        CollectionActions.registerAll(api, kelma, screens, new FakeAccounts());
        kelma.note("hund", "Hund", "dog", List.of());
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

    @Test
    void browseSelectsAndSaysWhichNotesAreSelected() throws Exception {
        assertEquals(false, result("guiSelectCard", "{\"card\":" + hundCard + "}"), "Browse isn't showing");
        assertEquals(List.of(), result("guiSelectedNotes", "{}"));
        assertEquals(List.of(hundCard), result("guiBrowse", "{\"query\":\"deck:Japanese\"}"));
        assertEquals(true, result("guiSelectCard", "{\"card\":" + hundCard + "}"));
        assertEquals(true, result("guiSelectNote", "{\"note\":" + hundCard + "}"), "a card id, despite its name");
        screens.selection = hundCard;
        assertEquals(List.of(hund), result("guiSelectedNotes", "{}"));
        result("guiEditNote", "{\"note\":" + hund + "}");
        assertEquals("edit hund", screens.asked.get(screens.asked.size() - 1));
        assertEquals("Note was not found: 5", reply("guiEditNote", "{\"note\":5}").get("error"));
    }

    @Test
    void theAddScreenIsOpenedAndFilledIn() throws Exception {
        String note = "{\"deckName\":\"Japanese\",\"modelName\":\"Basic\",\"fields\":{\"Front\":\"neko\"}}";
        assertEquals("Add Note dialog is not open", reply("guiAddNoteSetData", "{\"note\":" + note + "}").get("error"));
        result("guiAddCards", "{\"note\":" + note + "}");
        assertEquals(true, result("guiAddNoteSetData", "{\"note\":" + note + ",\"append\":true}"));
        assertEquals("append {Front=neko}", screens.asked.get(screens.asked.size() - 1));
    }

    @Test
    void theReviewerIsWorkedWithItsOwnControls() throws Exception {
        assertEquals(false, result("guiReviewActive", "{}"));
        assertNull(result("guiCurrentCard", "{}"));
        assertEquals(false, result("guiShowAnswer", "{}"));

        screens.reviewer = new KelmaReviewerState("Japanese", hundCard, false, false);
        assertEquals(true, result("guiReviewActive", "{}"));
        Map<?, ?> current = (Map<?, ?>) result("guiCurrentCard", "{}");
        assertEquals(hundCard, current.get("cardId"));
        assertEquals("Card 1", current.get("template"));
        assertEquals(List.of(1, 2, 3, 4), current.get("buttons"));
        assertEquals("Hund", current.get("question"));
        assertEquals(true, result("guiShowAnswer", "{}"));
        assertEquals(true, result("guiShowQuestion", "{}"));
        assertEquals(true, result("guiStartCardTimer", "{}"));
        assertEquals(true, result("guiPlayAudio", "{}"));
        assertEquals(false, result("guiAnswerCard", "{\"ease\":3}"), "the answer isn't showing");
        assertEquals(false, result("guiUndo", "{}"));

        screens.reviewer = new KelmaReviewerState("Japanese", hundCard, true, true);
        assertEquals(false, result("guiAnswerCard", "{\"ease\":5}"));
        assertEquals(true, result("guiAnswerCard", "{\"ease\":3}"));
        assertEquals(true, result("guiUndo", "{}"));
        assertEquals(List.of("answer", "question", "timer", "audio", "answered 3", "undo"), screens.asked);
    }

    @Test
    void decksImportAndQuitAreAskedOfTheApp() throws Exception {
        assertNull(result("guiDeckBrowser", "{}"));
        assertEquals(true, result("guiDeckOverview", "{\"name\":\"Japanese\"}"));
        assertEquals(false, result("guiDeckReview", "{\"name\":\"Nowhere\"}"));
        assertNull(result("guiImportFile", "{\"path\":\"/tmp/cards.apkg\"}"));
        assertNull(result("guiImportFile", "{}"));
        assertNull(result("guiExitAnki", "{}"));
        long deadline = System.currentTimeMillis() + 5_000;
        while (!screens.asked.contains("quit") && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertEquals(List.of("deck list", "overview Japanese", "study Nowhere", "import /tmp/cards.apkg", "import null",
                "quit"), screens.asked, "quitting comes after the reply");
        assertTrue(screens.asked.contains("quit"));
    }
}
