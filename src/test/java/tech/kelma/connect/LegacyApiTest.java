package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The legacy API's rules, as Anki-Connect's API guide (API_LEGACY.md) states them. */
class LegacyApiTest {
    @TempDir
    Path dir;

    private Settings settings;
    private Origins origins;
    private LegacyApi api;
    private final List<String> asked = new ArrayList<>();
    /** The learner's answers, in turn; "Not now" once they run out. */
    private final List<String> answers = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        settings = Settings.load(dir.resolve("config.json"));
        origins = new Origins(settings, origin -> {
            asked.add(origin);
            return answers.isEmpty() ? Origins.NOT_NOW : answers.remove(0);
        });
        api = new LegacyApi(settings, origins);
    }

    private Object reply(String json) throws Exception {
        return api.reply(Json.parse(json), null);
    }

    private static Map<String, Object> envelope(Object result, String error) {
        return LegacyApi.envelope(result, error);
    }

    @Test
    void versionsFiveAndSixReplyInTheEnvelopeAndFourBare() throws Exception {
        assertEquals(envelope(6, null), reply("{\"action\":\"version\",\"version\":6}"));
        assertEquals(envelope(6, null), reply("{\"action\":\"version\",\"version\":\" 6 \"}"));
        assertEquals(envelope(6, null), reply("{\"action\":\"version\",\"version\":6.0,\"params\":[]}"));
        assertEquals(6, reply("{\"action\":\"version\"}"));
        assertEquals(6, reply("{\"action\":\"version\",\"version\":null,\"params\":null}"));
        // A failure keeps the envelope at every version.
        assertEquals(envelope(null, "unsupported action"), reply("{\"action\":\"nothing\"}"));
        assertEquals(envelope(null, "params must be an object"),
                reply("{\"action\":\"version\",\"version\":6,\"params\":\"x\"}"));
        assertEquals(envelope(null, "version must be a whole number"),
                reply("{\"action\":\"version\",\"version\":6.5}"));
    }

    @Test
    void aKeyIsNeededOnceSetExceptToAskPermission() throws Exception {
        settings.apiKey = "secret";
        assertEquals(envelope(null, "valid api key must be provided"), reply("{\"action\":\"version\",\"version\":6}"));
        assertEquals(envelope(null, "valid api key must be provided"),
                reply("{\"action\":\"version\",\"version\":6,\"key\":\"wrong\"}"));
        assertEquals(envelope(6, null), reply("{\"action\":\"version\",\"version\":6,\"key\":\"secret\"}"));
        Map<String, Object> granted = new LinkedHashMap<>();
        granted.put("permission", "granted");
        granted.put("requireApikey", true);
        granted.put("version", 6);
        assertEquals(envelope(granted, null), reply("{\"action\":\"requestPermission\",\"version\":6}"));
    }

    @Test
    void apiReflectListsTheSupportedActions() throws Exception {
        // The guide's own example: an unknown scope and an unknown action are left out.
        assertEquals(envelope(Map.of("scopes", List.of("actions"), "actions", List.of("apiReflect")), null),
                reply("{\"action\":\"apiReflect\",\"version\":6,\"params\":{\"scopes\":[\"actions\",\"invalidType\"],"
                        + "\"actions\":[\"apiReflect\",\"invalidMethod\"]}}"));
        assertEquals(envelope(Map.of("scopes", List.of()), null), reply("{\"action\":\"apiReflect\",\"version\":6}"));
        assertEquals(envelope(Map.of("scopes", List.of("actions"),
                "actions", List.of("apiReflect", "multi", "requestPermission", "version")), null),
                reply("{\"action\":\"apiReflect\",\"version\":6,\"params\":{\"scopes\":\"actions\"}}"));
    }

    @Test
    void multiRunsEachRequestWithItsOwnVersionAndKeyAndCarriesOn() throws Exception {
        List<Object> replies = List.of(6, envelope(6, null), envelope(null, "unsupported action"), envelope(6, null));
        assertEquals(envelope(replies, null),
                reply("{\"action\":\"multi\",\"version\":6,\"params\":{\"actions\":[{\"action\":\"version\"},"
                        + "{\"action\":\"version\",\"version\":6},{\"action\":\"nope\",\"version\":6},"
                        + "{\"action\":\"version\",\"version\":\"6\"}]}}"));
        settings.apiKey = "secret";
        assertEquals(envelope(List.of(envelope(null, "valid api key must be provided"), envelope(6, null)), null),
                reply("{\"action\":\"multi\",\"version\":6,\"key\":\"secret\",\"params\":{\"actions\":["
                        + "{\"action\":\"version\",\"version\":6},"
                        + "{\"action\":\"version\",\"version\":6,\"key\":\"secret\"}]}}"));
        assertEquals(envelope(null, "actions must be an array of requests"),
                reply("{\"action\":\"multi\",\"version\":6,\"key\":\"secret\",\"params\":{\"actions\":{}}}"));
    }

    @Test
    void multiNestsSixteenLevelsAndNoDeeper() throws Exception {
        String inner = "{\"action\":\"version\",\"version\":6}";
        String sixteen = inner;
        for (int level = 0; level < 16; level++) {
            sixteen = "{\"action\":\"multi\",\"version\":6,\"params\":{\"actions\":[" + sixteen + "]}}";
        }
        Object reply = reply(sixteen);
        for (int level = 0; level < 16; level++) {
            reply = ((List<?>) ((Map<?, ?>) reply).get("result")).get(0);
        }
        assertEquals(envelope(6, null), reply);
        Object deeper = reply("{\"action\":\"multi\",\"version\":6,\"params\":{\"actions\":[" + sixteen + "]}}");
        for (int level = 0; level < 16; level++) {
            deeper = ((List<?>) ((Map<?, ?>) deeper).get("result")).get(0);
        }
        assertEquals(envelope(null, "multi can nest at most 16 levels"), deeper);
    }

    @Test
    void permissionIsGrantedToProgramsAndAllowedOriginsAndTheLearnerDecidesTheRest() throws Exception {
        Map<String, Object> granted = new LinkedHashMap<>();
        granted.put("permission", "granted");
        granted.put("requireApikey", false);
        granted.put("version", 6);
        Object ask = Json.parse("{\"action\":\"requestPermission\",\"version\":6}");
        Map<String, Object> denied = envelope(Map.of("permission", "denied"), null);
        assertEquals(envelope(granted, null), api.reply(ask, null), "a program on this computer");
        assertEquals(envelope(granted, null), api.reply(ask, "http://localhost"));
        assertEquals(List.of(), asked, "neither needs the learner");

        assertEquals(denied, api.reply(ask, "chrome-extension://asbplayer"), "not now");
        answers.add(Origins.ALLOW);
        assertEquals(envelope(granted, null), api.reply(ask, "chrome-extension://asbplayer"), "asked again, allowed");
        assertEquals(envelope(granted, null), api.reply(ask, "chrome-extension://asbplayer"), "and kept");
        answers.add(Origins.NEVER);
        assertEquals(denied, api.reply(ask, "https://never.example"));
        assertEquals(denied, api.reply(ask, "https://never.example"), "never asked again");
        assertEquals(List.of("chrome-extension://asbplayer", "chrome-extension://asbplayer", "https://never.example"),
                asked);
        Settings saved = Settings.load(dir.resolve("config.json"));
        assertEquals(List.of("http://localhost", "chrome-extension://asbplayer"), saved.webCorsOriginList);
        assertEquals(List.of("https://never.example"), saved.ignoreOriginList);
    }

    @Test
    void manyRequestsFromOneOriginShareOneQuestion() throws Exception {
        java.util.concurrent.CountDownLatch question = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger questions = new java.util.concurrent.atomic.AtomicInteger();
        Origins waiting = new Origins(settings, origin -> {
            questions.incrementAndGet();
            try {
                question.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return Origins.ALLOW;
        });
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(3);
        List<java.util.concurrent.Future<Boolean>> answered = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            answered.add(pool.submit(() -> waiting.ask("chrome-extension://yomitan")));
        }
        Thread.sleep(200);
        question.countDown();
        for (java.util.concurrent.Future<Boolean> each : answered) {
            assertEquals(true, each.get());
        }
        pool.shutdown();
        assertEquals(1, questions.get(), "one dialog, one answer for all");
    }

    /** The actions dropped for 1.0 (docs/COMPATIBILITY.md) answer as Anki-Connect does for one it doesn't know. */
    @Test
    void theActionsThatOnlyMakeSenseInAnkiAreUnsupported() throws Exception {
        List<String> dropped = List.of(
                "clearUnusedTags", "getCollectionStatsHTML", "getEaseFactors", "getMediaDirPath", "guiCheckDatabase",
                "modelFieldDescriptions", "modelFieldFonts", "modelFieldSetDescription", "modelFieldSetFont",
                "modelFieldSetFontSize", "reloadCollection", "removeEmptyNotes", "setEaseFactors",
                "setSpecificValueOfCard", "updateNoteModel");
        for (String action : dropped) {
            assertEquals(envelope(null, "unsupported action"),
                    reply("{\"action\":\"" + action + "\",\"version\":6}"), action);
        }
    }
}
