package tech.kelma.connect;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The HTTP side, as Anki-Connect clients expect it: the legacy API at {@code /} by POST (or GET with a JSON body),
 * CORS for browser clients, and a preflight any origin may make. A browser origin that isn't allowed is answered with
 * Anki-Connect's error reply saying to allow it in Kelma Review (which asks at once), so the app can show it. Legacy
 * bodies may be 128 MiB, room for a 64 MiB media file in base64.
 */
final class HttpTransport implements AutoCloseable {
    static final int MAX_LEGACY_BODY = 128 << 20;

    private final Settings settings;
    private final Origins origins;
    private final LegacyApi legacy;
    private final int maxBody;
    private HttpServer server;
    private ExecutorService executor;

    HttpTransport(Settings settings, Origins origins, LegacyApi legacy) {
        this(settings, origins, legacy, MAX_LEGACY_BODY);
    }

    HttpTransport(Settings settings, Origins origins, LegacyApi legacy, int maxBody) {
        this.settings = settings;
        this.origins = origins;
        this.legacy = legacy;
        this.maxBody = maxBody;
    }

    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(settings.webBindAddress, settings.webBindPort), 64);
        executor = Executors.newFixedThreadPool(4, task -> {
            Thread thread = new Thread(task, "kelma-connect-http");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        server.start();
    }

    /** The port it listens on (the configured one, or the one chosen for port 0). */
    int port() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        if (server != null) {
            server.stop(0);
            executor.shutdownNow();
            try {
                executor.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String origin = exchange.getRequestHeaders().getFirst("Origin");
            cors(exchange, origin);
            String method = exchange.getRequestMethod();
            if (method.equals("OPTIONS")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            if (!method.equals("POST") && !method.equals("GET")) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            if (!exchange.getRequestURI().getPath().equals("/")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            byte[] body = read(exchange.getRequestBody());
            if (body == null) {
                send(exchange, 413, LegacyApi.envelope(null, "The request is larger than 128 MiB"));
                return;
            }
            Object request;
            try {
                request = Json.parse(new String(body, StandardCharsets.UTF_8));
            } catch (Json.ParseException e) {
                send(exchange, 200, LegacyApi.envelope(null, "The request isn't JSON: " + e.getMessage()));
                return;
            }
            if (!origins.allows(origin) && !asksPermission(request)) {
                // A reply the app can read: an empty refusal showed up in asbplayer as a JSON parse error.
                send(exchange, 200, LegacyApi.envelope(null, origins.refuse(origin)));
                return;
            }
            send(exchange, 200, legacy.reply(request, origin));
        }
    }

    private static boolean asksPermission(Object request) {
        return request instanceof Map<?, ?> body && "requestPermission".equals(body.get("action"));
    }

    /** Browsers may read every reply, rejections included, and preflight JSON and Authorization headers. */
    private static void cors(HttpExchange exchange, String origin) {
        if (origin == null) {
            return;
        }
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", origin);
        headers.set("Vary", "Origin");
        headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        // Chrome asks before a public page reaches this computer's address (Private Network Access).
        if ("true".equals(exchange.getRequestHeaders().getFirst("Access-Control-Request-Private-Network"))) {
            headers.set("Access-Control-Allow-Private-Network", "true");
        }
    }

    /** The body, or null when it is larger than allowed. */
    private byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[64 << 10];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (out.size() + read > maxBody) {
                return null;
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void send(HttpExchange exchange, int status, Object reply) throws IOException {
        byte[] json = Json.write(reply).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, json.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(json);
        }
    }
}
