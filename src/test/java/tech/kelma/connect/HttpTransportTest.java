package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** KelmaConnect over HTTP, as asbplayer (a browser extension) and desktop programs reach it. */
class HttpTransportTest {
    private static final String VERSION_REQUEST = "{\"action\":\"version\",\"version\":6}";
    private static final String VERSION_6 = "{\"result\": 6, \"error\": null}";

    @TempDir
    Path dir;

    private Origins origins;
    /** What the learner answers when a browser asks. */
    private final java.util.concurrent.atomic.AtomicReference<String> answer =
            new java.util.concurrent.atomic.AtomicReference<>(Origins.NOT_NOW);
    private HttpTransport transport;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() throws Exception {
        Settings settings = Settings.load(dir.resolve("config.json"));
        settings.webBindPort = 0;
        origins = new Origins(settings, origin -> answer.get());
        transport = new HttpTransport(settings, origins, new LegacyApi(settings, origins), null, 1024);
        transport.start();
    }

    @AfterEach
    void tearDown() {
        transport.close();
    }

    private HttpResponse<String> send(String method, String body, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + transport.port() + "/"))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json");
        if (origin != null) {
            request.header("Origin", origin);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aProgramPostsOrGetsWithABody() throws Exception {
        HttpResponse<String> post = send("POST", "{\"action\":\"version\",\"version\":6}", null);
        assertEquals(200, post.statusCode());
        assertEquals("{\"result\": 6, \"error\": null}", post.body());
        assertTrue(post.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertEquals(VERSION_6, send("GET", VERSION_REQUEST, null).body());
        assertEquals("6", send("POST", "{\"action\":\"version\"}", null).body());
        assertTrue(send("POST", "not json", null).body()
                .startsWith("{\"result\": null, \"error\": \"The request isn't JSON"));
        assertEquals(405, send("PUT", "{}", null).statusCode());
    }

    @Test
    void aBrowserAsksPermissionThenUsesItOnceAllowed() throws Exception {
        String extension = "chrome-extension://asbplayer";
        HttpResponse<String> preflight = send("OPTIONS", null, extension);
        assertEquals(200, preflight.statusCode(), "any origin may preflight");
        assertEquals(extension, preflight.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        assertTrue(preflight.headers().firstValue("Access-Control-Allow-Headers").orElse("").contains("Content-Type"));

        HttpResponse<String> refused = send("POST", "{\"action\":\"version\",\"version\":6}", extension);
        assertEquals(200, refused.statusCode());
        assertEquals("{\"result\": null, \"error\": \"Kelma Review is asking whether chrome-extension://asbplayer "
                + "may use KelmaConnect. Choose Allow there, then try again.\"}", refused.body(),
                "the app can read and show the refusal");
        assertEquals(extension, refused.headers().firstValue("Access-Control-Allow-Origin").orElse(null),
                "the browser may read the refusal");
        assertEquals("{\"result\": {\"permission\": \"denied\"}, \"error\": null}",
                send("POST", "{\"action\":\"requestPermission\",\"version\":6}", extension).body());

        answer.set(Origins.ALLOW);
        assertEquals("{\"result\": {\"permission\": \"granted\", \"requireApikey\": false, \"version\": 6}, "
                + "\"error\": null}",
                send("POST", "{\"action\":\"requestPermission\",\"version\":6}", extension).body());
        assertEquals(VERSION_6, send("POST", VERSION_REQUEST, extension).body());
    }

    @Test
    void anAppThatJustCallsIsToldToAllowItAndKelmaAsksAtOnce() throws Exception {
        String extension = "chrome-extension://asbplayer";
        answer.set(Origins.ALLOW);
        assertTrue(send("POST", VERSION_REQUEST, extension).body().contains("Choose Allow there, then try again"));
        for (int i = 0; i < 100 && !origins.allows(extension); i++) {
            Thread.sleep(20);
        }
        assertEquals(VERSION_6, send("POST", VERSION_REQUEST, extension).body(), "allowed once the learner said so");

        String never = "https://never.example";
        answer.set(Origins.NEVER);
        send("POST", VERSION_REQUEST, never);
        for (int i = 0; i < 100 && !send("POST", VERSION_REQUEST, never).body().contains("you chose Never"); i++) {
            Thread.sleep(20);
        }
        assertTrue(send("POST", VERSION_REQUEST, never).body().contains("you chose Never"));
    }

    @Test
    void aBodyTooLargeIsRefusedReadably() throws Exception {
        HttpResponse<String> large = send("POST", "{\"action\":\"version\",\"pad\":\"" + "x".repeat(2000) + "\"}",
                "http://localhost");
        assertEquals(413, large.statusCode());
        assertEquals("http://localhost", large.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        assertTrue(large.body().contains("larger than 128 MiB"));
    }
}
