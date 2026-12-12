package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.kelma.plugin.KelmaNewNote;

/** asbplayer's actions, as Anki-Connect's legacy API guide describes them, over Kelma's collection. */
class CollectionActionsTest {
    @TempDir
    Path dir;

    private FakeKelma kelma;
    private final FakeScreens screens = new FakeScreens();
    private LegacyApi api;

    @BeforeEach
    void setUp() throws Exception {
        Settings settings = Settings.load(dir.resolve("config.json"));
        kelma = new FakeKelma();
        api = new LegacyApi(settings, new Origins(settings, origin -> Origins.NOT_NOW));
        CollectionActions.registerAll(api, kelma, screens, new FakeAccounts());
        kelma.note("hund", "Hund", "dog", List.of("animals"));
    }

    private Object result(String action, String params) throws Exception {
        Map<?, ?> envelope = (Map<?, ?>) api.reply(request(action, params), null);
        assertEquals(null, envelope.get("error"), action + ": " + envelope.get("error"));
        return envelope.get("result");
    }

    private String error(String action, String params) throws Exception {
        Map<?, ?> envelope = (Map<?, ?>) api.reply(request(action, params), null);
        return (String) envelope.get("error");
    }

    private static Object request(String action, String params) throws Exception {
        return Json.parse("{\"action\":\"" + action + "\",\"version\":6,\"params\":" + params + "}");
    }

    /** A note to add to Japanese with these fields (JSON) and more (JSON members, or empty). */
    private static String note(String fields, String more) {
        return "{\"note\":{\"deckName\":\"Japanese\",\"modelName\":\"Basic\",\"fields\":" + fields + more + "}}";
    }

    @Test
    void decksAndNoteTypesAreNamedAsKelmaNamesThem() throws Exception {
        assertEquals(List.of("Default", "Japanese"), result("deckNames", "{}"));
        assertEquals(List.of("Basic"), result("modelNames", "{}"));
        assertEquals(List.of("Front", "Back"), result("modelFieldNames", "{\"modelName\":\"Basic\"}"));
        assertEquals("model was not found: Nope", error("modelFieldNames", "{\"modelName\":\"Nope\"}"));
        assertEquals(Ids.of("Mining"), result("createDeck", "{\"deck\":\"Mining\"}"));
        assertTrue(kelma.decks.contains("Mining"));
        Map<?, ?> model = (Map<?, ?>) result("createModel", "{\"modelName\":\"Sentence\","
                + "\"inOrderFields\":[\"Sentence\",\"Audio\"],\"css\":\".card{}\",\"cardTemplates\":"
                + "[{\"Name\":\"Card 1\",\"Front\":\"{{Sentence}}\",\"Back\":\"{{Audio}}\"}]}");
        assertEquals("Sentence", model.get("name"));
        assertEquals(List.of(Map.of("name", "Sentence", "ord", 0), Map.of("name", "Audio", "ord", 1)),
                model.get("flds"));
    }

    @Test
    void notesAreFoundAndReadWithStableNumbers() throws Exception {
        long hund = Ids.of("hund");
        assertEquals(List.of(hund), result("findNotes", "{\"query\":\"\\\"Front:Hund\\\"\"}"));
        assertEquals("\"Front:Hund\"", kelma.searches.get(0), "Anki's search reaches Kelma as written");
        List<?> info = (List<?>) result("notesInfo", "{\"notes\":[" + hund + ", 42]}");
        Map<?, ?> note = (Map<?, ?>) info.get(0);
        assertEquals(List.of("noteId", "profile", "tags", "fields", "modelName", "mod", "cards"),
                List.copyOf(note.keySet()));
        assertEquals(hund, note.get("noteId"));
        assertEquals("Basic", note.get("modelName"));
        assertEquals(Map.of("value", "Hund", "order", 0), ((Map<?, ?>) note.get("fields")).get("Front"));
        assertEquals(Map.of(), info.get(1), "a note that doesn't exist");
        assertEquals(List.of(Map.of("noteId", hund, "mod", 1_700_000_000L)),
                result("notesModTime", "{\"notes\":[" + hund + "]}"));
    }

    @Test
    void cardsShowKelmasStateInAnkisNumbersWithoutEase() throws Exception {
        long card = kelma.notes.get("hund").getCardIds().get(0);
        Map<?, ?> info = (Map<?, ?>) ((List<?>) result("cardsInfo", "{\"cards\":[" + card + "]}")).get(0);
        assertEquals(card, info.get("cardId"));
        assertEquals("Japanese", info.get("deckName"));
        assertEquals("Basic", info.get("modelName"));
        assertEquals(Ids.of("hund"), info.get("note"));
        assertEquals(2, info.get("type"));
        assertEquals(2, info.get("queue"));
        assertEquals(9, info.get("interval"));
        assertTrue(!info.containsKey("factor"), "ease is Anki's only");
        assertEquals(List.of(Map.of("cardId", card, "queue", 2)),
                result("cardsInfo", "{\"cards\":[" + card + "],\"fields\":[\"cardId\",\"queue\"]}"));
        assertEquals(java.util.Arrays.asList(false, null), result("areSuspended", "{\"cards\":[" + card + ", 7]}"),
                "null for a card that doesn't exist");
        assertEquals(List.of(Map.of("cardId", card, "mod", 1_700_000_100L), Map.of()),
                result("cardsModTime", "{\"cards\":[" + card + ", 7]}"));
    }

    @Test
    void aNoteIsAddedWithItsMediaAsAnkiConnectWouldAddIt() throws Exception {
        String png = Base64.getEncoder().encodeToString("png".getBytes(StandardCharsets.UTF_8));
        String mp3 = Base64.getEncoder().encodeToString("mp3".getBytes(StandardCharsets.UTF_8));
        long id = ((Number) result("addNote", note("{\" front \":\"猫\",\"Back\":null}",
                ",\"tags\":\" asbplayer mining \","
                + "\"picture\":{\"filename\":\"cat.png\",\"data\":\"" + png + "\",\"fields\":\"Back\"},"
                + "\"audio\":[{\"filename\":\"neko.mp3\",\"data\":\"" + mp3 + "\",\"fields\":[\"Back\"]}]")))
                .longValue();
        var added = kelma.notes.values().stream().filter(n -> n.getFields().get("Front").equals("猫"))
                .findFirst().orElseThrow();
        assertEquals(Ids.of(added.getGuid()), id);
        assertEquals("[sound:neko.mp3]<img src=\"cat.png\">", added.getFields().get("Back"), "media at the end");
        assertEquals(List.of("asbplayer", "mining"), added.getTags());
        assertArrayEquals("png".getBytes(StandardCharsets.UTF_8), kelma.media.get("cat.png"));
    }

    @Test
    void aNoteIsRefusedInAnkiConnectsWords() throws Exception {
        assertEquals("Model name is required",
                error("addNote", "{\"note\":{\"deckName\":\"Japanese\",\"fields\":{}}}"));
        assertEquals("Deck name is required", error("addNote", "{\"note\":{\"modelName\":\"Basic\",\"fields\":{}}}"));
        assertEquals("deck was not found: Nope",
                error("addNote", note("{\"Front\":\"x\"}", "").replace("Japanese", "Nope")));
        assertEquals("model was not found: Nope",
                error("addNote", "{\"note\":{\"deckName\":\"Japanese\",\"modelName\":\"Nope\",\"fields\":{}}}"));
        assertEquals("cannot create note because it is empty",
                error("addNote", note("{\"Back\":\"x\"}", "")));
        assertEquals("cannot create note because it is empty (unknown fields for model \"Basic\": \"Question\")",
                error("addNote", "{\"note\":{\"deckName\":\"Japanese\",\"modelName\":\"Basic\","
                        + "\"fields\":{\"Question\":\"x\"}}}"));
        assertEquals("Field values must be strings: Front",
                error("addNote", note("{\"Front\":[1]}", "")));
    }

    @Test
    void aDuplicateIsFoundByItsFirstFieldUnlessAllowed() throws Exception {
        kelma.search = query -> query.contains("Front:Hund") ? List.of("hund") : List.of();
        String note = "{\"deckName\":\"Japanese\",\"modelName\":\"Basic\",\"fields\":{\"Front\":\"<b>Hund</b>\"}";
        assertEquals("cannot create note because it is a duplicate", error("addNote", "{\"note\":" + note + "}}"));
        assertTrue(kelma.searches.get(0).contains("\"mid:1\""), kelma.searches.get(0));
        result("addNote", "{\"note\":" + note + ",\"options\":{\"allowDuplicate\":\"true\"}}}");
        String otherDeck = ",\"options\":{\"duplicateScope\":\"deck\","
                + "\"duplicateScopeOptions\":{\"deckName\":\"Default\"}}";
        result("addNote", "{\"note\":" + note + otherDeck + "}}");
    }

    @Test
    void aNotesFieldsTagsAndMediaAreUpdated() throws Exception {
        long hund = Ids.of("hund");
        String mp3 = Base64.getEncoder().encodeToString("mp3".getBytes(StandardCharsets.UTF_8));
        assertEquals(null, result("updateNoteFields", "{\"note\":{\"id\":\"" + hund + "\","
                + "\"fields\":{\"back\":\"the dog\",\"Nope\":\"x\"},"
                + "\"audio\":{\"filename\":\"hund.mp3\",\"data\":\"" + mp3 + "\",\"fields\":\"Front\"}}}"));
        var note = kelma.notes.get("hund");
        assertEquals("Hund[sound:hund.mp3]", note.getFields().get("Front"), "appended to what the field had");
        assertEquals("the dog", note.getFields().get("Back"));
        result("addTags", "{\"notes\":[" + hund + "],\"tags\":\"pets  german\"}");
        assertEquals(List.of("animals", "pets", "german"), kelma.notes.get("hund").getTags());
        result("addTags", "{\"notes\":[" + hund + "],\"tags\":\"PETS\",\"add\":false}");
        assertEquals(List.of("animals", "german"), kelma.notes.get("hund").getTags());
        assertTrue(error("updateNoteFields", "{\"note\":{\"id\":42,\"fields\":{}}}").startsWith("Note was not found"));
    }

    @Test
    void mediaIsStoredAndAnUnchangedFileSkipped() throws Exception {
        String data = Base64.getEncoder().encodeToString("abc".getBytes(StandardCharsets.UTF_8));
        assertEquals("a.mp3", result("storeMediaFile", "{\"filename\":\"a.mp3\",\"data\":\"" + data + "\"}"));
        assertEquals(null, result("storeMediaFile", "{\"filename\":\"a.mp3\",\"data\":\"" + data + "\","
                + "\"skipHash\":\"" + MediaSources.md5("abc".getBytes(StandardCharsets.UTF_8)) + "\"}"));
        assertEquals("You must provide a \"data\", \"path\", or \"url\" field.",
                error("storeMediaFile", "{\"filename\":\"b.mp3\"}"));
    }

    @Test
    void browseAndAddOpenKelmasScreens() throws Exception {
        assertEquals(kelma.notes.get("hund").getCardIds(), result("guiBrowse", "{\"query\":\"deck:Japanese\"}"));
        assertEquals(List.of("deck:Japanese"), screens.browsed);
        assertEquals(0L, ((Number) result("guiAddCards", "{\"note\":{\"deckName\":\"Japanese\",\"modelName\":\"Basic\","
                + "\"fields\":{\"Front\":\"犬\"},\"tags\":[\"asbplayer\"]}}")).longValue());
        assertEquals(List.of(new KelmaNewNote("Japanese", 1L, Map.of("Front", "犬"), List.of("asbplayer"))),
                screens.addScreens);
    }

    @Test
    void aCardMadeOnThisDeviceGetsANumberJavaScriptCanHold() throws Exception {
        long local = -7_905_228_485_522_703_218L;
        var hund = kelma.notes.get("hund");
        kelma.cards.put(local, new tech.kelma.plugin.KelmaCardInfo(local, "hund", "Japanese", 1, "new", false, false, 0,
                null, 0, null, null, 0, 0, 1_700_000_200_000L));
        kelma.notes.put("hund", new tech.kelma.plugin.KelmaNote("hund", hund.getNoteTypeId(), hund.getFields(),
                hund.getTags(), hund.getModifiedAtMillis(), List.of(hund.getCardIds().get(0), local)));
        List<?> found = (List<?>) result("findCards", "{\"query\":\"deck:Japanese\"}");
        long number = ((Number) found.get(1)).longValue();
        assertTrue(number > 0 && number < (1L << 53), "a safe integer: " + number);
        Map<?, ?> info = (Map<?, ?>) ((List<?>) result("cardsInfo", "{\"cards\":[" + number + "]}")).get(0);
        assertEquals(number, info.get("cardId"), "the client's number comes back");
        assertEquals(0, info.get("type"));
        Map<?, ?> note = (Map<?, ?>) ((List<?>) result("notesInfo", "{\"notes\":[" + Ids.of("hund") + "]}")).get(0);
        assertEquals(List.of(hund.getCardIds().get(0), number), note.get("cards"));
        // A fresh KelmaConnect (after a restart) still finds it.
        LegacyApi fresh = new LegacyApi(Settings.load(dir.resolve("config.json")), new Origins(
                Settings.load(dir.resolve("config.json")), origin -> Origins.NOT_NOW));
        CollectionActions.registerAll(fresh, kelma, screens, new FakeAccounts());
        Map<?, ?> again = (Map<?, ?>) fresh.reply(Json.parse("{\"action\":\"areSuspended\",\"version\":6,"
                + "\"params\":{\"cards\":[" + number + "]}}"), null);
        assertEquals(List.of(false), again.get("result"));
    }

    @Test
    void kelmasRefusalIsTheActionsError() throws Exception {
        assertEquals("A deck needs a name", error("createDeck", "{\"deck\":\" \"}"));
    }
}
