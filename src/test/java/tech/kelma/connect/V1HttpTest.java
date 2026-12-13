package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** API v1 over HTTP: POST only, empty-bodied rejections a browser can read, and the API key as a Bearer token. */
class V1HttpTest {
    private static final String TAGS = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tags.list\"}";

    @TempDir
    Path dir;

    private V1Harness v1;
    private HttpTransport transport;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() throws Exception {
        v1 = new V1Harness(dir);
        v1.settings.webBindPort = 0;
        transport = new HttpTransport(v1.settings, v1.origins, new LegacyApi(v1.settings, v1.origins), v1.api, 4096);
        transport.start();
    }

    @AfterEach
    void tearDown() {
        transport.close();
        v1.context.operations.close();
    }

    private HttpResponse<String> send(String method, String body, Map<String, String> headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + transport.port()
                + "/api/v1")).method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).header("Content-Type", "application/json");
        headers.forEach(request::header);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void repliesAndErrorsAre200AndNotificationsAre204() throws Exception {
        HttpResponse<String> reply = send("POST", TAGS, Map.of());
        assertEquals(200, reply.statusCode());
        assertEquals("{\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": []}", reply.body());
        HttpResponse<String> unparsable = send("POST", "{", Map.of());
        assertEquals(200, unparsable.statusCode());
        assertTrue(unparsable.body().contains("-32700"));
        assertEquals(204, send("POST", "{\"jsonrpc\":\"2.0\",\"method\":\"tags.list\"}", Map.of()).statusCode());
        HttpResponse<String> get = send("GET", null, Map.of());
        assertEquals(405, get.statusCode());
        assertEquals("", get.body());
        assertEquals(413, send("POST", "[" + (TAGS + ",").repeat(100) + TAGS + "]", Map.of()).statusCode());
    }

    @Test
    void anOriginNotAllowedIsRefusedExceptToAskPermission() throws Exception {
        Map<String, String> page = Map.of("Origin", "https://example.com");
        HttpResponse<String> refused = send("POST", TAGS, page);
        assertEquals(403, refused.statusCode());
        assertEquals("", refused.body());
        assertEquals("https://example.com", refused.headers().firstValue("Access-Control-Allow-Origin").orElse(null),
                "a browser can read the refusal");
        HttpResponse<String> asked = send("POST", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":"
                + "\"access.requestPermission\"}", page);
        assertEquals(200, asked.statusCode());
        assertEquals("{\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": {\"permission\": \"denied\", "
                + "\"requireApiKey\": false}}", asked.body());
        v1.settings.webCorsOriginList = List.of("https://example.com");
        assertEquals(200, send("POST", TAGS, page).statusCode());
        assertEquals(200, send("OPTIONS", null, Map.of("Origin", "https://other.example")).statusCode());
    }

    @Test
    void theApiKeyIsABearerToken() throws Exception {
        v1.settings.apiKey = "secret";
        assertEquals(401, send("POST", TAGS, Map.of()).statusCode());
        assertEquals(401, send("POST", TAGS, Map.of("Authorization", "Bearer wrong")).statusCode());
        assertEquals(200, send("POST", TAGS, Map.of("Authorization", "Bearer secret")).statusCode());
        HttpResponse<String> asked = send("POST", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":"
                + "\"access.requestPermission\"}", Map.of());
        assertEquals(200, asked.statusCode(), "asking needs no key");
        assertTrue(asked.body().contains("\"requireApiKey\": true") && !asked.body().contains("secret"));
    }

    @Test
    void requestsAndRepliesAreLoggedWhenAsked() throws Exception {
        Path log = dir.resolve("api.log");
        v1.settings.apiLogPath = log.toString();
        send("POST", TAGS, Map.of());
        String logged = java.nio.file.Files.readString(log);
        assertTrue(logged.contains(" request " + TAGS + "\n"), logged);
        assertTrue(logged.contains(" reply {\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": []}\n"), logged);
    }
}
