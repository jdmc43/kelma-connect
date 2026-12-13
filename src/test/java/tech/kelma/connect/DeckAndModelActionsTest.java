package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import tech.kelma.plugin.KelmaTemplate;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.kelma.plugin.KelmaNoteType;

/** Deck options groups, deck counts, daily totals and note type changes, as Anki-Connect's guide has them. */
class DeckAndModelActionsTest {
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
        kelma.note("hund", "Hund", "dog", List.of());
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

    private Map<?, ?> config(String deck) throws Exception {
        return (Map<?, ?>) result("getDeckConfig", "{\"deck\":\"" + deck + "\"}");
    }

    @Test
    void aDecksOwnOptionsAreAGroupOfOne() throws Exception {
        Map<?, ?> own = config("Japanese");
        assertEquals(Ids.of("Japanese"), own.get("id"), "numbered as the deck is");
        assertEquals("Japanese", own.get("name"));
        assertEquals(Map.of("perDay", 20, "delays", List.of(1, 10), "bury", true), own.get("new"));
        assertEquals(false, result("getDeckConfig", "{\"deck\":\"Nowhere\"}"));

        assertEquals(true, result("saveDeckConfig",
                "{\"config\":{\"id\":" + own.get("id") + ",\"new\":{\"perDay\":35},\"rev\":{\"fuzz\":0.05}}}"));
        assertEquals(35, kelma.deckOptions("Japanese").getNewCardsPerDay(), "the rest stay; Anki-only keys ignored");
        assertEquals(200, kelma.deckOptions("Japanese").getMaximumReviewsPerDay());
        assertEquals(false, result("saveDeckConfig", "{\"config\":{\"id\":" + own.get("id") + ",\"name\":\"X\"}}"),
                "a deck's own options have its name");
        assertEquals(false, result("saveDeckConfig", "{\"config\":{\"id\":5,\"new\":{\"perDay\":1}}}"));
        assertEquals(false, result("setDeckConfigId", "{\"decks\":[\"Default\"],\"configId\":" + own.get("id") + "}"),
                "Kelma can't share a deck's own options");
        assertEquals(false, result("removeDeckConfigId", "{\"configId\":" + own.get("id") + "}"));
    }

    @Test
    void presetsAreGroupsThatDecksShare() throws Exception {
        long copy = (Long) result("cloneDeckConfigId", "{\"name\":\"Copy of Default\"}");
        assertEquals(FakeKelma.DEFAULTS, kelma.presets().get(0).getOptions(), "from Kelma's defaults");
        long intense = (Long) result("cloneDeckConfigId",
                "{\"name\":\"Intense\",\"cloneFrom\":" + Ids.of("Japanese") + "}");
        assertEquals(false, result("cloneDeckConfigId", "{\"name\":\"X\",\"cloneFrom\":12345}"));

        assertEquals(true, result("setDeckConfigId", "{\"decks\":[\"Japanese\",\"default\"],\"configId\":" + intense
                + "}"));
        assertEquals(intense, config("Japanese").get("id"));
        assertEquals("Intense", config("Default").get("name"));
        assertEquals(false, result("setDeckConfigId", "{\"decks\":[\"Nowhere\"],\"configId\":" + intense + "}"));

        assertEquals(true, result("saveDeckConfig",
                "{\"config\":{\"id\":" + intense + ",\"name\":\"Hard\",\"lapse\":{\"delays\":[5.0]}}}"));
        assertEquals(List.of(5), kelma.deckOptions("Default").getRelearningStepsMinutes(), "for every deck using it");
        assertEquals("Hard", config("Japanese").get("name"));
        assertEquals(false, result("saveDeckConfig",
                "{\"config\":{\"id\":" + intense + ",\"name\":\"copy OF default\"}}"), "a name another preset has");
        assertEquals(false, result("saveDeckConfig", "{\"config\":{\"id\":" + intense + ",\"maxTaken\":\"long\"}}"));

        assertEquals(true, result("removeDeckConfigId", "{\"configId\":" + intense + "}"));
        assertEquals(Ids.of("Japanese"), config("Japanese").get("id"), "the deck keeps the options as its own");
        assertEquals(List.of(5), kelma.deckOptions("Japanese").getRelearningStepsMinutes());
        assertEquals(true, result("removeDeckConfigId", "{\"configId\":" + copy + "}"));
        assertTrue(kelma.presets().isEmpty());
    }

    @Test
    void deckStatsAndDailyTotals() throws Exception {
        Map<?, ?> stats = (Map<?, ?>) result("getDeckStats", "{\"decks\":[\"Japanese\",\"Spanish::Verbs\"]}");
        assertEquals(List.of(String.valueOf(Ids.of("Japanese")), String.valueOf(Ids.of("Spanish::Verbs"))),
                List.copyOf(stats.keySet()));
        assertEquals(Map.of("deck_id", Ids.of("Japanese"), "name", "Japanese", "new_count", 0, "learn_count", 0,
                "review_count", 1, "total_in_deck", 1), stats.get(String.valueOf(Ids.of("Japanese"))));
        assertEquals("Verbs", ((Map<?, ?>) stats.get(String.valueOf(Ids.of("Spanish::Verbs")))).get("name"));
        assertTrue(kelma.decks.contains("Spanish::Verbs"), "an unknown deck is made, as Anki does");

        kelma.reviewedDays.put("2026-08-10", 12);
        kelma.reviewedDays.put("2026-08-09", 3);
        assertEquals(12, result("getNumCardsReviewedToday", "{}"));
        assertEquals(List.of(List.of("2026-08-10", 12), List.of("2026-08-09", 3)),
                result("getNumCardsReviewedByDay", "{}"));
    }

    @Test
    void noteTypesChangeWithTheEditor() throws Exception {
        result("updateModelTemplates", "{\"model\":{\"name\":\"Basic\",\"templates\":{\"Card 1\":{\"Front\":\"<b>"
                + "{{Front}}</b>\",\"Back\":\"\"},\"Card 9\":{\"Front\":\"x\"}}}}");
        KelmaNoteType basic = kelma.noteTypes().get(0);
        assertEquals("<b>{{Front}}</b>", basic.getTemplates().get(0).getFront());
        assertEquals("{{FrontSide}}<hr id=answer>{{Back}}", basic.getTemplates().get(0).getBack(), "empty: kept");

        result("updateModelStyling", "{\"model\":{\"name\":\"Basic\",\"css\":\".card { font-size: 20px; }\"}}");
        assertEquals(1, result("findAndReplaceInModels", "{\"modelName\":\"Basic\",\"findText\":\"20px\","
                + "\"replaceText\":\"24px\",\"front\":false,\"back\":false}"));
        assertEquals(0, result("findAndReplaceInModels", "{\"model\":{\"modelName\":\"Basic\",\"findText\":\"none\","
                + "\"replaceText\":\"x\"}}"));
        assertEquals(".card { font-size: 24px; }", kelma.noteTypes().get(0).getCss());

        result("modelTemplateRename", "{\"modelName\":\"Basic\",\"oldTemplateName\":\"Card 1\","
                + "\"newTemplateName\":\"Recall\"}");
        assertEquals("Recall", kelma.noteTypes().get(0).getTemplates().get(0).getName());
        assertEquals("template was not found: Card 1", reply("modelTemplateRename",
                "{\"modelName\":\"Basic\",\"oldTemplateName\":\"Card 1\",\"newTemplateName\":\"X\"}").get("error"));

        result("modelTemplateAdd", "{\"modelName\":\"Basic\",\"template\":{\"Name\":\"Reverse\","
                + "\"Front\":\"{{Back}}\",\"Back\":\"{{Front}}\"}}");
        assertEquals(List.of("Recall", "Reverse"), kelma.noteTypes().get(0).getTemplates().stream()
                .map(KelmaTemplate::getName).toList());
        assertEquals("Template name already exists: Reverse", reply("modelTemplateAdd", "{\"modelName\":\"Basic\","
                + "\"template\":{\"Name\":\"Reverse\",\"Front\":\"x\",\"Back\":\"y\"}}").get("error"));
        result("modelTemplateRemove", "{\"modelName\":\"Basic\",\"templateName\":\"Recall\"}");
        assertEquals("Reverse", kelma.noteTypes().get(0).getTemplates().get(0).getName());
        result("modelTemplateAdd", "{\"modelName\":\"Basic\",\"template\":{\"Name\":\"Recall\","
                + "\"Front\":\"{{Front}}\",\"Back\":\"{{Back}}\"}}");

        result("modelFieldAdd", "{\"modelName\":\"Basic\",\"fieldName\":\"Extra\",\"index\":0}");
        result("modelFieldAdd", "{\"modelName\":\"Basic\",\"fieldName\":\"Front\"}");
        result("modelFieldRename", "{\"modelName\":\"Basic\",\"oldFieldName\":\"Back\",\"newFieldName\":\"Answer\"}");
        result("modelFieldReposition", "{\"modelName\":\"Basic\",\"fieldName\":\"Extra\",\"index\":99}");
        assertEquals(List.of("Front", "Answer", "Extra"), kelma.noteTypes().get(0).getFields());
        result("modelFieldRemove", "{\"modelName\":\"Basic\",\"fieldName\":\"Extra\"}");
        assertEquals(List.of("Front", "Answer"), kelma.noteTypes().get(0).getFields());
        assertNull(reply("modelFieldAdd",
                "{\"modelName\":\"Basic\",\"fieldName\":\"Front\",\"index\":1}").get("error"));
        assertEquals(List.of("Answer", "Front"), kelma.noteTypes().get(0).getFields(), "an existing field only moves");
    }
}
