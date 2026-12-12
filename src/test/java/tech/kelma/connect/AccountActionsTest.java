package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.kelma.plugin.KelmaAccount;

/** Profiles (Kelma's accounts), syncing, packages and deleting media, as Anki-Connect's guide has them. */
class AccountActionsTest {
    @TempDir
    Path dir;

    private final FakeAccounts accounts = new FakeAccounts();
    private FakeKelma kelma;
    private LegacyApi api;

    @BeforeEach
    void setUp() throws Exception {
        Settings settings = Settings.load(dir.resolve("config.json"));
        kelma = new FakeKelma();
        api = new LegacyApi(settings, new Origins(settings, origin -> Origins.NOT_NOW));
        CollectionActions.registerAll(api, kelma, new FakeScreens(), accounts);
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
    void profilesAreTheAccountsOnThisDevice() throws Exception {
        KelmaAccount mika = new KelmaAccount("mika@example.org", "https://kelma.tech");
        KelmaAccount mikaAtHome = new KelmaAccount("mika@example.org", "https://sync.home.lan");
        KelmaAccount sam = new KelmaAccount("sam@example.org", "https://kelma.tech");
        accounts.accounts.addAll(List.of(mika, mikaAtHome, sam));
        assertNull(result("getActiveProfile", "{}"));
        accounts.active = sam;
        assertEquals(List.of("mika@example.org (https://kelma.tech)", "mika@example.org (https://sync.home.lan)",
                "sam@example.org"), result("getProfiles", "{}"), "one name on two servers says which");
        assertEquals("sam@example.org", result("getActiveProfile", "{}"));
        kelma.note("hund", "Hund", "dog", List.of());
        List<?> notes = (List<?>) result("notesInfo", "{\"notes\":[" + Ids.of("hund") + "]}");
        assertEquals("sam@example.org", ((Map<?, ?>) notes.get(0)).get("profile"));

        assertEquals(true, result("loadProfile", "{\"name\":\"sam@example.org\"}"), "already open");
        assertEquals(false, result("loadProfile", "{\"name\":\"kim@example.org\"}"));
        assertEquals(true, result("loadProfile", "{\"name\":\"mika@example.org (https://sync.home.lan)\"}"));
        long deadline = System.currentTimeMillis() + 5_000;
        while (accounts.asked.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertEquals(List.of("switch mika@example.org"), accounts.asked, "after the reply");
    }

    @Test
    void syncWaitsForKelmasSyncAndGivesItsReason() throws Exception {
        assertNull(result("sync", "{}"));
        accounts.syncFailure = "Sign in to Kelma to sync";
        assertEquals("Sign in to Kelma to sync", reply("sync", "{}").get("error"));
    }

    @Test
    void packagesGoToAndComeFromFiles() throws Exception {
        Path apkg = dir.resolve("out/Japanese.apkg");
        assertEquals(true, result("exportPackage",
                "{\"deck\":\"japanese\",\"path\":\"" + apkg + "\",\"includeSched\":true}"));
        assertEquals("apkg japanese with scheduling", Files.readString(apkg));
        assertEquals(false, result("exportPackage", "{\"deck\":\"Nowhere\",\"path\":\"" + apkg + "\"}"));

        assertEquals(true, result("importPackage", "{\"path\":\"" + apkg + "\"}"));
        assertEquals(List.of("Japanese.apkg: apkg japanese with scheduling"), kelma.imported);
        assertEquals("file was not found: " + dir.resolve("none.apkg"),
                reply("importPackage", "{\"path\":\"" + dir.resolve("none.apkg") + "\"}").get("error"));
    }

    @Test
    void mediaIsDeletedOrTheReasonGiven() throws Exception {
        kelma.media.put("bell.mp3", "x".getBytes(StandardCharsets.UTF_8));
        assertNull(result("deleteMediaFile", "{\"filename\":\"bell.mp3\"}"));
        assertFalse(kelma.media.containsKey("bell.mp3"));
        assertNull(result("deleteMediaFile", "{\"filename\":\"never.mp3\"}"));
        assertEquals("synced.mp3 has synced", reply("deleteMediaFile", "{\"filename\":\"synced.mp3\"}").get("error"));
    }
}
