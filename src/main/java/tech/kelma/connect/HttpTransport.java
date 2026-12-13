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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The HTTP side, as Anki-Connect clients expect it: the legacy API at {@code /} by POST (or GET with a JSON body),
 * API v1 at {@code /api/v1} by POST, CORS for browser clients, and a preflight any origin may make. A legacy request
 * from a browser origin that isn't allowed is answered with Anki-Connect's error reply saying to allow it in Kelma
 * Review (which asks at once), so the app can show it. Legacy bodies may be 128 MiB, room for a 64 MiB media file in
 * base64.
 */
final class HttpTransport implements AutoCloseable {
    static final int MAX_LEGACY_BODY = 128 << 20;

    private final Settings settings;
    private final Origins origins;
    private final LegacyApi legacy;
    private final V1Api v1;
    private final int maxBody;
    private HttpServer server;
    private ExecutorService executor;

    HttpTransport(Settings settings, Origins origins, LegacyApi legacy, V1Api v1) {
        this(settings, origins, legacy, v1, MAX_LEGACY_BODY);
    }

    /** [maxBody] bounds legacy bodies; API v1's are at most 16 MiB (or [maxBody], when smaller). */
    HttpTransport(Settings settings, Origins origins, LegacyApi legacy, V1Api v1, int maxBody) {
        this.settings = settings;
        this.origins = origins;
        this.legacy = legacy;
        this.v1 = v1;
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
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/api/v1") && v1 != null) {
                handleV1(exchange, origin, method);
                return;
            }
            if (!method.equals("POST") && !method.equals("GET")) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            if (!path.equals("/")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            byte[] body = read(exchange.getRequestBody(), maxBody);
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
            Object reply = legacy.reply(request, origin);
            log(body, reply);
            send(exchange, 200, reply);
        }
    }

    private static boolean asksPermission(Object request) {
        return request instanceof Map<?, ?> body && "requestPermission".equals(body.get("action"));
    }

    /**
     * API v1: JSON-RPC by POST. A rejection has an empty body: 405 for another method, 413 for a body over 16 MiB,
     * 403 for an origin that isn't allowed, 401 without the API key ({@code access.requestPermission} needs
     * neither). Replies, errors included, are 200; a reply to notifications only is 204.
     */
    private void handleV1(HttpExchange exchange, String origin, String method) throws IOException {
        if (!method.equals("POST")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }
        byte[] body = read(exchange.getRequestBody(), Math.min(maxBody, V1Api.MAX_BODY));
        if (body == null) {
            exchange.sendResponseHeaders(413, -1);
            return;
        }
        Object request = null;
        String unparsable = null;
        try {
            request = Json.parse(new String(body, StandardCharsets.UTF_8));
        } catch (Json.ParseException e) {
            unparsable = e.getMessage();
        }
        boolean asks = request instanceof Map<?, ?> single && "access.requestPermission".equals(single.get("method"));
        if (!asks && !origins.allows(origin)) {
            exchange.sendResponseHeaders(403, -1);
            return;
        }
        if (!asks && settings.requiresKey() && !bearerMatches(exchange.getRequestHeaders().getFirst("Authorization"))) {
            exchange.sendResponseHeaders(401, -1);
            return;
        }
        Object reply = unparsable != null ? V1Api.parseFailure("The request isn't JSON: " + unparsable)
                : v1.reply(request, origin);
        log(body, reply);
        if (reply == null) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        send(exchange, 200, reply);
    }

    /** Appends the request and its reply to {@code apiLogPath}, when set; logging never fails a request. */
    private void log(byte[] request, Object reply) {
        String path = settings.apiLogPath;
        if (path == null) {
            return;
        }
        String entry = Instant.now() + " request " + new String(request, StandardCharsets.UTF_8).strip() + "\n"
                + Instant.now() + " reply " + (reply == null ? "(none)" : Json.write(reply)) + "\n";
        synchronized (this) {
            try {
                Files.writeString(Path.of(path), entry, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException | RuntimeException ignored) {
                // A log that can't be written isn't the client's problem.
            }
        }
    }

    private boolean bearerMatches(String header) {
        String prefix = "Bearer ";
        return header != null && header.regionMatches(true, 0, prefix, 0, prefix.length())
                && MessageDigest.isEqual(header.substring(prefix.length()).trim().getBytes(StandardCharsets.UTF_8),
                settings.apiKey.getBytes(StandardCharsets.UTF_8));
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

    /** The body, or null when it is larger than [maxBody]. */
    private static byte[] read(InputStream in, int maxBody) throws IOException {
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
