package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Kelma's words over KelmaConnect: the extension reads and changes the words Kelma Review's Words view shows. */
class WordActionsTest {
    @TempDir
    Path dir;

    private FakeKelma kelma;
    private LegacyApi api;

    @BeforeEach
    void setUp() throws Exception {
        Settings settings = Settings.load(dir.resolve("config.json"));
        kelma = new FakeKelma();
        api = new LegacyApi(settings, new Origins(settings, origin -> Origins.NOT_NOW));
        CollectionActions.registerAll(api, kelma, new FakeScreens(), new FakeAccounts());
        kelma.note("hund", "Hund", "dog", List.of("animals"));
    }

    private Map<?, ?> reply(String action, String params) throws Exception {
        return (Map<?, ?>) api.reply(Json.parse("{\"action\":\"" + action + "\",\"version\":6,\"params\":" + params + "}"), null);
    }

    @Test
    void wordsAreReadAndChangedWithTheNotesNumbersEveryActionUses() throws Exception {
        long hund = Ids.of("hund");
        Map<?, ?> changed = reply("kelmaWordOperations", "{\"operations\":["
                + "{\"id\":\"00000000-0000-4000-8000-000000000001\",\"op\":\"link\",\"language\":\"de\",\"lemma\":\"de:Hund\",\"note\":\"" + hund + "\",\"how\":\"card-maker\",\"at\":5},"
                + "{\"id\":\"00000000-0000-4000-8000-000000000002\",\"op\":\"mark\",\"language\":\"de\",\"lemma\":\"de:Katze\",\"state\":\"stable\",\"at\":6},"
                + "{\"id\":\"00000000-0000-4000-8000-000000000003\",\"op\":\"explode\",\"language\":\"de\",\"lemma\":\"de:Haus\"}]}");
        assertEquals(null, changed.get("error"));
        List<?> results = (List<?>) changed.get("result");
        assertEquals(List.of(true, true, false), results.stream().map(r -> ((Map<?, ?>) r).get("applied")).toList());
        assertEquals("unknown op explode", ((Map<?, ?>) results.get(2)).get("error"));
        assertEquals("hund", kelma.wordOperations.get(0).getNoteGuid(), "the note's number became its guid");

        Map<?, ?> words = (Map<?, ?>) reply("kelmaWords", "{\"language\":\"de\"}").get("result");
        assertEquals(List.of(Map.of("lemma", "de:Hund", "note", String.valueOf(hund), "how", "card-maker", "at", 5L)), words.get("links"));
        assertEquals(List.of(Map.of("lemma", "de:Katze", "state", "stable", "at", 6L)), words.get("marks"));
        List<?> cards = (List<?>) words.get("cards");
        assertEquals(String.valueOf(hund), ((Map<?, ?>) cards.get(0)).get("note"), "a card's note numbered as cardsInfo numbers it");
        assertEquals(List.of("de"), reply("kelmaWordLanguages", "{}").get("result"));
    }

    @Test
    void aNoteThatIsntThereIsRefused() throws Exception {
        Map<?, ?> refused = reply("kelmaWordOperations", "{\"operations\":[{\"id\":\"x\",\"op\":\"link\",\"language\":\"de\",\"lemma\":\"de:Hund\",\"note\":\"12345\",\"how\":\"linker\",\"at\":1}]}");
        assertEquals("note was not found", refused.get("error"));
        assertEquals("note must be a note's number", reply("kelmaWordOperations", "{\"operations\":[{\"id\":\"x\",\"op\":\"link\",\"language\":\"de\",\"lemma\":\"de:Hund\",\"note\":\"abc\",\"how\":\"linker\",\"at\":1}]}").get("error"));
    }
}
