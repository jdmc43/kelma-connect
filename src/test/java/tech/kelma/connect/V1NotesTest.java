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
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaTemplate;

/** API v1's notes and tags. */
class V1NotesTest {
    @TempDir
    Path dir;

    private V1Harness v1;
    private String hund;
    private String katze;

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
        v1.kelma.note("hund", "Hund", "dog", List.of("animals", "German"));
        v1.kelma.note("katze", "Katze", "cat", List.of("animals::pets"));
        hund = V1Harness.id(Ids.of("hund"));
        katze = V1Harness.id(Ids.of("katze"));
    }

    @AfterEach
    void tearDown() {
        v1.context.operations.close();
    }

    private static String note(String front, String extra) {
        return "{\"noteType\":{\"name\":\"Basic\"},\"deck\":{\"name\":\"Japanese\"},\"fields\":{\"Front\":\""
                + front + "\",\"Back\":\"b\"}" + extra + "}";
    }

    @Test
    void aNoteIsReadWithItsTypeCardsAndTimes() throws Exception {
        Map<?, ?> note = v1.map("notes.get", "{\"id\":" + hund + "}");
        assertEquals(hund.replace("\"", ""), note.get("id"));
        assertEquals(Map.of("id", "1", "name", "Basic"), note.get("noteType"));
        assertEquals(Map.of("Front", "Hund", "Back", "dog"), note.get("fields"));
        assertEquals(List.of("animals", "German"), note.get("tags"));
        assertEquals(1, ((List<?>) note.get("cardIds")).size());
        assertEquals("2023-11-14T22:13:20Z", note.get("modifiedAt"));
        assertEquals("notFound: No note 5.", v1.error("notes.get", "{\"id\":\"5\"}"));
        List<?> items = (List<?>) v1.map("notes.getMany", "{\"ids\":[" + katze + ",\"5\"," + katze + "]}")
                .get("items");
        assertEquals(3, items.size());
        assertEquals(2L, ((Number) ((Map<?, ?>) items.get(2)).get("index")).longValue());
        assertTrue(((Map<?, ?>) items.get(1)).containsKey("error"));
        assertEquals(((Map<?, ?>) items.get(0)).get("result"), ((Map<?, ?>) items.get(2)).get("result"));
    }

    @Test
    void searchesArePagedWithCursorsAndSorted() throws Exception {
        v1.kelma.note("maus", "Maus", "mouse", List.of());
        Map<?, ?> first = v1.map("notes.search", "{\"query\":\"\",\"limit\":2}");
        assertEquals(2, ((List<?>) first.get("ids")).size());
        String cursor = (String) first.get("nextCursor");
        Map<?, ?> second = v1.map("notes.search", "{\"query\":\"\",\"limit\":2,\"cursor\":\"" + cursor + "\"}");
        assertEquals(1, ((List<?>) second.get("ids")).size());
        assertEquals(null, second.get("nextCursor"));
        assertEquals("staleCursor", v1.error("notes.search", "{\"query\":\"\",\"limit\":2,\"cursor\":\"" + cursor
                + "\"}").split(":")[0], "a cursor is used once");
        List<?> sorted = (List<?>) v1.map("notes.search",
                "{\"query\":\"\",\"sort\":{\"column\":\"noteFld\",\"direction\":\"descending\"}}").get("ids");
        assertEquals(List.of(Ids.of("maus"), Ids.of("katze"), Ids.of("hund")).stream().map(String::valueOf).toList(),
                sorted);
        assertTrue(v1.error("notes.search", "{\"query\":\"\",\"sort\":{\"column\":\"cardDue\","
                + "\"direction\":\"ascending\"}}").startsWith("invalidParams: Kelma sorts by"));
        v1.kelma.search = query -> {
            throw new KelmaPluginException(KelmaPluginException.Kind.Invalid, "Unbalanced quote");
        };
        assertEquals("invalidSearch: Unbalanced quote", v1.error("notes.search", "{\"query\":\"\\\"\"}"));
    }

    @Test
    void validationReportsEachIssue() throws Exception {
        v1.kelma.search = query -> query.contains("Front:Hund") ? List.of("hund") : List.of();
        Map<?, ?> fine = v1.map("notes.validate", "{\"note\":" + note("Maus", "") + "}");
        assertEquals(Map.of("valid", true, "issues", List.of(), "duplicateNoteIds", List.of()), fine);
        Map<?, ?> repeat = v1.map("notes.validate", "{\"note\":" + note("Hund", ",\"tags\":[\"two words\"]") + "}");
        assertEquals(false, repeat.get("valid"));
        assertEquals(List.of(hund.replace("\"", "")), repeat.get("duplicateNoteIds"));
        assertEquals(List.of("invalidTag", "duplicate"), types(repeat));
        assertEquals(true, v1.map("notes.validate", "{\"note\":" + note("Hund",
                ",\"duplicates\":{\"allow\":true}") + "}").get("valid"));
        Map<?, ?> empty = v1.map("notes.validate", "{\"note\":{\"noteType\":{\"id\":\"1\"},\"deck\":{\"name\":"
                + "\"Japanese\"},\"fields\":{\"Back\":\"b\",\"Extra\":\"x\"}}}");
        assertEquals(List.of("unknownField", "emptyFirstField", "emptyQuestions"), types(empty));
        assertEquals("notFound: No deck \"Nope\".", v1.error("notes.validate", "{\"note\":{\"noteType\":"
                + "{\"name\":\"Basic\"},\"deck\":{\"name\":\"Nope\"},\"fields\":{}}}"));
        assertTrue(v1.error("notes.validate", "{\"note\":" + note("A", ",\"duplicates\":{\"scope\":\"deck\"}") + "}")
                .startsWith("invalidParams: note/duplicates/deck must be given"));
    }

    @Test
    void clozeNotesNeedClozeDeletionsWhereTheTypeShowsThem() throws Exception {
        v1.kelma.noteTypes.add(new KelmaNoteType(2L, "Cloze", true, List.of("Text", "Extra"),
                List.of(new KelmaTemplate("Cloze", "{{cloze:Text}}", "{{cloze:Text}}<br>{{Extra}}")), ""));
        String cloze = "{\"noteType\":{\"name\":\"Cloze\"},\"deck\":{\"name\":\"Default\"},\"fields\":";
        assertEquals(List.of("missingCloze"), types(v1.map("notes.validate", "{\"note\":" + cloze
                + "{\"Text\":\"plain\"}}}")));
        assertEquals(List.of("notClozeField"), types(v1.map("notes.validate", "{\"note\":" + cloze
                + "{\"Text\":\"{{c1::a}}\",\"Extra\":\"{{c2::b}}\"}}}")));
        assertEquals(List.of("notClozeNoteType"), types(v1.map("notes.validate", "{\"note\":"
                + note("{{c1::x}}", "") + "}")));
    }

    private static List<Object> types(Map<?, ?> validation) {
        return ((List<?>) validation.get("issues")).stream().map(issue -> (Object) ((Map<?, ?>) issue).get("type"))
                .toList();
    }

    @Test
    void notesAreCreatedAloneOrTogether() throws Exception {
        Map<?, ?> made = v1.map("notes.create", note("Maus", ",\"tags\":[\"new\"]").replaceFirst("^\\{", "{"));
        assertEquals(1, ((List<?>) made.get("cardIds")).size());
        assertEquals(List.of("new"), v1.kelma.notes.get("added-3").getTags());
        Map<?, ?> refused = v1.errorObject("notes.create", note("", ""));
        assertEquals(1002L, ((Number) refused.get("code")).longValue());
        assertEquals("emptyFirstField", ((Map<?, ?>) ((List<?>) ((Map<?, ?>) refused.get("data")).get("issues"))
                .get(0)).get("type"));

        List<?> items = (List<?>) v1.map("notes.createMany", "{\"notes\":[" + note("Vogel", "") + ","
                + note("", "") + "]}").get("items");
        assertTrue(((Map<?, ?>) items.get(0)).containsKey("result"));
        assertTrue(((Map<?, ?>) items.get(1)).containsKey("error"));

        int before = v1.kelma.notes.size();
        Map<?, ?> atomic = v1.errorObject("notes.createMany", "{\"atomic\":true,\"notes\":[" + note("Fisch", "")
                + "," + note("Fisch", "") + "]}");
        assertEquals("validationFailed", ((Map<?, ?>) atomic.get("data")).get("type"));
        assertEquals(before, v1.kelma.notes.size(), "nothing is added");
        List<?> both = (List<?>) v1.map("notes.createMany", "{\"atomic\":true,\"notes\":[" + note("Fisch", "")
                + "," + note("Wal", "") + "]}").get("items");
        assertEquals(2, both.size());
        assertEquals(before + 2, v1.kelma.notes.size());
        assertEquals(Map.of("items", List.of()), v1.result("notes.createMany", "{\"notes\":[],\"atomic\":true}"));
    }

    @Test
    void anUpdateMergesFieldsAndReplacesTags() throws Exception {
        Map<?, ?> updated = v1.map("notes.update", "{\"id\":" + hund + ",\"patch\":{\"fields\":{\"Back\":\"hound\"},"
                + "\"tags\":[\"pets\"]}}");
        assertEquals(Map.of("Front", "Hund", "Back", "hound"), updated.get("fields"));
        assertEquals(List.of("pets"), updated.get("tags"));
        assertEquals("invalidParams: The patch is empty.", v1.error("notes.update", "{\"id\":" + hund
                + ",\"patch\":{}}"));
        assertEquals("validationFailed: The note has no field named Extra.", v1.error("notes.update",
                "{\"id\":" + hund + ",\"patch\":{\"fields\":{\"Extra\":\"x\"}}}"));
    }

    @Test
    void deletingRepeatsTheResultForARepeatedId() throws Exception {
        List<?> items = (List<?>) v1.map("notes.delete", "{\"ids\":[" + hund + ",\"5\"," + hund + "]}")
                .get("items");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) items.get(0)).get("result"));
        assertTrue(((Map<?, ?>) items.get(1)).containsKey("error"));
        assertEquals(Map.of("changed", true), ((Map<?, ?>) items.get(2)).get("result"));
        assertEquals(List.of("katze"), List.copyOf(v1.kelma.notes.keySet()));
    }

    @Test
    void tagsAreListedAddedRemovedAndRenamed() throws Exception {
        assertEquals(List.of("animals", "animals::pets", "German"), v1.result("tags.list", null));
        List<?> added = (List<?>) v1.map("tags.add", "{\"noteIds\":[" + hund + "," + katze + "],"
                + "\"tags\":[\"german\"]}").get("items");
        assertEquals(Map.of("changed", false), ((Map<?, ?>) added.get(0)).get("result"), "any case counts");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) added.get(1)).get("result"));
        List<?> removed = (List<?>) v1.map("tags.remove", "{\"noteIds\":[" + katze + "],\"tags\":[\"GERMAN\"]}")
                .get("items");
        assertEquals(Map.of("changed", true), ((Map<?, ?>) removed.get(0)).get("result"));
        assertEquals(Map.of("changedCount", 2L), Map.of("changedCount",
                ((Number) v1.map("tags.replace", "{\"from\":\"Animals\",\"to\":\"tiere\",\"allNotes\":true}")
                        .get("changedCount")).longValue()));
        assertEquals(List.of("tiere::pets"), v1.kelma.notes.get("katze").getTags());
        assertTrue(v1.error("tags.replace", "{\"from\":\"a\",\"to\":\"b\"}").startsWith("invalidParams"),
                "no selector isn't every note");
        assertTrue(v1.error("tags.replace", "{\"from\":\"a\",\"to\":\"b\",\"allNotes\":false}")
                .startsWith("invalidParams"));
    }
}
