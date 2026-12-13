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
import tech.kelma.plugin.KelmaTemplate;

/** API v1's note types, and the fields their templates use. */
class V1NoteTypesTest {
    @TempDir
    Path dir;

    private V1Harness v1;

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
    }

    @AfterEach
    void tearDown() {
        v1.context.operations.close();
    }

    private static final String VOCAB = "{\"name\":\"Vocab\",\"fields\":[{\"name\":\"Word\"},{\"name\":\"Meaning\","
            + "\"fontSize\":30}],\"templates\":[{\"name\":\"Recall\",\"questionHtml\":\"{{Word}}\","
            + "\"answerHtml\":\"{{Meaning}}\"}],\"css\":\".card{}\"";

    @Test
    void aNoteTypeIsReadAndMade() throws Exception {
        assertEquals(List.of(Map.of("id", "1", "name", "Basic")), v1.result("noteTypes.list", null));
        Map<?, ?> basic = v1.map("noteTypes.get", "{\"noteType\":{\"name\":\"Basic\"}}");
        assertEquals("normal", basic.get("kind"));
        assertEquals("Front", basic.get("sortField"));
        assertEquals("Front", ((Map<?, ?>) ((List<?>) basic.get("fields")).get(0)).get("name"));
        assertEquals("{{Front}}", ((Map<?, ?>) ((List<?>) basic.get("templates")).get(0)).get("questionHtml"));

        Map<?, ?> made = v1.map("noteTypes.create", VOCAB + "}");
        assertEquals("Vocab", made.get("name"));
        assertEquals(".card{}", made.get("css"));
        assertTrue(v1.error("noteTypes.create", VOCAB + "}").startsWith("conflict"));
        assertTrue(v1.error("noteTypes.create", VOCAB.replace("Vocab", "V2").replace("Meaning", " word ") + "}")
                .startsWith("validationFailed: Two fields"), "field names compare as Anki compares them");
        assertTrue(v1.error("noteTypes.create", VOCAB.replace("Vocab", "V3") + ",\"sortField\":\"Meaning\"}")
                .startsWith("validationFailed: Kelma sorts notes by their first field"));
        assertTrue(v1.error("noteTypes.create", VOCAB.replace("Vocab", "V4") + ",\"latexSvg\":true}")
                .startsWith("validationFailed"));
        assertTrue(v1.error("noteTypes.create", "{\"name\":\"C\",\"kind\":\"cloze\",\"fields\":[{\"name\":\"T\"}],"
                + "\"templates\":[{\"name\":\"C\",\"questionHtml\":\"{{T}}\",\"answerHtml\":\"\"}]}")
                .startsWith("validationFailed: A cloze note type"));
        assertEquals("cloze", v1.map("noteTypes.create", "{\"name\":\"C\",\"kind\":\"cloze\",\"fields\":"
                + "[{\"name\":\"T\"}],\"templates\":[{\"name\":\"C\",\"questionHtml\":\"{{cloze:T}}\","
                + "\"answerHtml\":\"{{cloze:T}}\"}]}").get("kind"));
    }

    @Test
    void aNoteTypeIsRenamedAndRestyled() throws Exception {
        Map<?, ?> updated = v1.map("noteTypes.update", "{\"noteType\":{\"id\":\"1\"},\"patch\":{\"name\":\"Simple\","
                + "\"css\":\".card{color:red}\",\"sortField\":\"Front\",\"latexHeader\":\"\"}}");
        assertEquals("Simple", updated.get("name"));
        assertEquals(".card{color:red}", updated.get("css"));
        assertTrue(v1.error("noteTypes.update", "{\"noteType\":{\"id\":\"1\"},\"patch\":{}}")
                .startsWith("invalidParams"));
        assertTrue(v1.error("noteTypes.update", "{\"noteType\":{\"id\":\"1\"},\"patch\":{\"latexHeader\":\"x\"}}")
                .startsWith("validationFailed"));
    }

    @Test
    void structureEditsAreCheckedTogetherThenSaved() throws Exception {
        Map<?, ?> edited = v1.map("noteTypes.editStructure", "{\"noteType\":{\"name\":\"Basic\"},\"edits\":["
                + "{\"op\":\"addField\",\"field\":{\"name\":\"Audio\"},\"index\":0},"
                + "{\"op\":\"updateField\",\"name\":\"Back\",\"patch\":{\"name\":\"Meaning\",\"rtl\":true}},"
                + "{\"op\":\"moveField\",\"name\":\"Audio\",\"index\":2},"
                + "{\"op\":\"updateTemplate\",\"name\":\"Card 1\",\"patch\":{\"name\":\"Recall\"}}]}");
        assertEquals(List.of("Front", "Meaning", "Audio"), ((List<?>) edited.get("fields")).stream()
                .map(field -> ((Map<?, ?>) field).get("name")).toList());
        assertEquals("Recall", ((Map<?, ?>) ((List<?>) edited.get("templates")).get(0)).get("name"));
        Map<?, ?> repeat = v1.errorObject("noteTypes.editStructure", "{\"noteType\":{\"name\":\"Basic\"},\"edits\":["
                + "{\"op\":\"removeField\",\"name\":\"Audio\"},{\"op\":\"addField\",\"field\":{\"name\":\"front\"}}]}");
        assertEquals("validationFailed", ((Map<?, ?>) repeat.get("data")).get("type"));
        assertEquals(1L, ((Number) ((Map<?, ?>) repeat.get("data")).get("index")).longValue());
        assertEquals(3, v1.kelma.noteTypes.get(0).getFields().size(), "nothing is saved when an edit fails");
        Map<?, ?> reversed = v1.map("noteTypes.editStructure", "{\"noteType\":{\"name\":\"Basic\"},\"edits\":["
                + "{\"op\":\"addTemplate\",\"template\":{\"name\":\"Reverse\",\"questionHtml\":\"{{Meaning}}\","
                + "\"answerHtml\":\"{{Front}}\"}},{\"op\":\"removeTemplate\",\"name\":\"Recall\"}]}");
        assertEquals(List.of("Reverse"), ((List<?>) reversed.get("templates")).stream()
                .map(template -> ((Map<?, ?>) template).get("name")).toList());
        assertTrue(v1.error("noteTypes.editStructure", "{\"noteType\":{\"name\":\"Basic\"},\"edits\":["
                + "{\"op\":\"addTemplate\",\"index\":0,\"template\":{\"name\":\"R\",\"questionHtml\":\"\","
                + "\"answerHtml\":\"\"}}]}").startsWith("validationFailed: Kelma adds a card template last"));
        assertTrue(v1.error("noteTypes.editStructure", "{\"noteType\":{\"name\":\"Basic\"},\"edits\":["
                + "{\"op\":\"moveTemplate\",\"name\":\"Reverse\",\"index\":0}]}").startsWith("unsupportedCapability"));
        assertTrue(v1.error("noteTypes.editStructure", "{\"noteType\":{\"name\":\"Basic\"},\"edits\":["
                + "{\"op\":\"removeField\",\"name\":\"Front\"},{\"op\":\"removeField\",\"name\":\"Meaning\"},"
                + "{\"op\":\"removeField\",\"name\":\"Audio\"}]}").startsWith("validationFailed: A note type needs"));
    }

    @Test
    void templateUsageReadsMustacheAsAnkiDoes() throws Exception {
        v1.kelma.noteTypes.add(new KelmaNoteType(5L, "Rich", false, List.of("Word", "Hint", "Audio", "Tags"),
                List.of(new KelmaTemplate("One", "{{#Hint}}{{hint:Hint}}{{/Hint}}<!-- {{Audio}} -->{{ Word }}"
                        + "{{FrontSide}}", "{{=<% %>=}}<%Audio%>{{Word}}<%type:Word%><%Tags%>")), ""));
        assertEquals(List.of(Map.of("templateName", "One", "questionFields", List.of("Hint", "Word"),
                "answerFields", List.of("Audio", "Word", "Tags"))), v1.result("noteTypes.getTemplateUsage",
                "{\"noteType\":{\"name\":\"Rich\"}}"));
    }

    @Test
    void textIsReplacedAndUnusedTypesDeleted() throws Exception {
        v1.map("noteTypes.create", VOCAB + "}");
        assertEquals(1L, ((Number) v1.map("noteTypes.replaceText", "{\"find\":\"{{Word}}\",\"replace\":"
                + "\"{{text:Word}}\",\"allNoteTypes\":true,\"targets\":[\"question\"]}").get("changedCount"))
                .longValue());
        assertEquals("{{text:Word}}", v1.kelma.noteTypes.get(1).getTemplates().get(0).getFront());
        assertTrue(v1.error("noteTypes.replaceText", "{\"find\":\"a\",\"replace\":\"b\"}").startsWith("invalidParams"));
        v1.kelma.note("hund", "Hund", "dog", List.of());
        v1.kelma.search = query -> query.equals("\"mid:1\"") ? List.of("hund") : List.of();
        List<?> items = (List<?>) v1.map("noteTypes.deleteUnused", "{\"noteTypes\":[{\"name\":\"Basic\"},"
                + "{\"name\":\"Vocab\"}]}").get("items");
        assertEquals("conflict", ((Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) items.get(0)).get("error")).get("data"))
                .get("type"));
        assertEquals(Map.of("changed", true), ((Map<?, ?>) items.get(1)).get("result"));
        assertEquals(1, v1.kelma.noteTypes.size());
    }
}
