package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** API v1's media files and packages. */
class V1MediaTest {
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

    private static String base64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void mediaIsStoredUnderTheNameKelmaGives() throws Exception {
        Map<?, ?> stored = (Map<?, ?>) v1.outcome("media.store", "{\"filename\":\"a.mp3\",\"source\":{\"data\":\""
                + base64("one") + "\"}}");
        assertEquals("a.mp3", stored.get("filename"));
        assertEquals("stored", stored.get("status"));
        assertEquals(MediaSources.digest("SHA-256", "one".getBytes(StandardCharsets.UTF_8)), stored.get("sha256"));
        Map<?, ?> renamed = (Map<?, ?>) v1.outcome("media.store", "{\"filename\":\"a.mp3\",\"source\":{\"data\":\""
                + base64("two") + "\"}}");
        assertEquals("2-a.mp3", renamed.get("filename"), "a different file gets a new name");
        assertTrue(v1.failure("media.store", "{\"filename\":\"a.mp3\",\"collision\":\"error\",\"source\":"
                + "{\"data\":\"" + base64("three") + "\"}}").startsWith("conflict"));
        Map<?, ?> replaced = (Map<?, ?>) v1.outcome("media.store", "{\"filename\":\"a.mp3\",\"collision\":"
                + "\"replace\",\"source\":{\"data\":\"" + base64("four") + "\"}}");
        assertEquals("a.mp3", replaced.get("filename"));
        assertEquals("four", new String(v1.kelma.media.get("a.mp3"), StandardCharsets.UTF_8));
        v1.kelma.media.put("synced.png", new byte[] {1});
        assertTrue(v1.failure("media.store", "{\"filename\":\"synced.png\",\"collision\":\"replace\",\"source\":"
                + "{\"data\":\"" + base64("x") + "\"}}").startsWith("conflict: Kelma keeps a media file"));
        Map<?, ?> skipped = (Map<?, ?>) v1.outcome("media.store", "{\"filename\":\"b.mp3\",\"source\":{\"data\":\""
                + base64("one") + "\"},\"skipIfHash\":{\"algorithm\":\"md5\",\"digest\":\""
                + MediaSources.md5("one".getBytes(StandardCharsets.UTF_8)) + "\"}}");
        assertEquals("skipped", skipped.get("status"));
        assertEquals(null, skipped.get("filename"));
        assertTrue(v1.error("media.store", "{\"filename\":\"../x\",\"source\":{\"data\":\"\"}}")
                .startsWith("invalidParams"));
        assertTrue(v1.error("media.store", "{\"filename\":\"x\",\"source\":{\"data\":\"a b\"}}")
                .startsWith("invalidParams"), "strict base64");
        Path file = Files.writeString(dir.resolve("c.txt"), "from disk");
        assertEquals("c.txt", ((Map<?, ?>) v1.outcome("media.store", "{\"filename\":\"c.txt\",\"source\":{\"path\":\""
                + file + "\"}}")).get("filename"));
        assertTrue(v1.failure("media.store", "{\"filename\":\"d.txt\",\"source\":{\"path\":\"" + dir.resolve("none")
                + "\"}}").startsWith("notFound"));
    }

    @Test
    void mediaIsReadListedAndDeleted() throws Exception {
        v1.kelma.media.put("cat.jpg", "meow".getBytes(StandardCharsets.UTF_8));
        v1.kelma.media.put("dog.png", new byte[] {2});
        assertEquals(Map.of("filename", "cat.jpg", "data", base64("meow")), v1.result("media.get",
                "{\"filename\":\"cat.jpg\"}"));
        assertTrue(v1.error("media.get", "{\"filename\":\"none.jpg\"}").startsWith("notFound"));
        assertEquals(List.of("cat.jpg"), v1.result("media.list", "{\"pattern\":\"*.jpg\"}"));
        assertEquals(List.of("cat.jpg", "dog.png"), v1.result("media.list", null));
        assertEquals(List.of("dog.png"), v1.result("media.list", "{\"pattern\":\"[d]o?.*\"}"));
        assertEquals(Map.of("changed", true), v1.result("media.delete", "{\"filename\":\"cat.jpg\"}"));
        assertTrue(v1.error("media.delete", "{\"filename\":\"cat.jpg\"}").startsWith("notFound"));
    }

    @Test
    void packagesAreImportedAndExported() throws Exception {
        Path apkg = Files.writeString(dir.resolve("deck.apkg"), "package");
        assertEquals(Map.of("completed", true), v1.outcome("packages.import", "{\"path\":\"" + apkg + "\"}"));
        assertEquals(List.of("deck.apkg: package"), v1.kelma.imported);
        assertTrue(v1.failure("packages.import", "{\"path\":\"" + dir.resolve("none.apkg") + "\"}")
                .startsWith("notFound"));
        Path out = dir.resolve("out/japanese.apkg");
        assertEquals(Map.of("path", out.toString()), v1.outcome("packages.export", "{\"deck\":{\"name\":"
                + "\"Japanese\"},\"path\":\"" + out + "\",\"includeScheduling\":true}"));
        assertEquals("apkg Japanese with scheduling", Files.readString(out));
        assertTrue(v1.error("packages.export", "{\"deck\":{\"name\":\"Nope\"},\"path\":\"x\"}")
                .startsWith("notFound"), "a missing deck fails before the operation starts");
    }
}
