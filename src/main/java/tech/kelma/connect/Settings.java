package tech.kelma.connect;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * KelmaConnect's settings, with Anki-Connect's names and defaults: the address and port it listens on, an optional
 * API key, the browser origins allowed ({@code webCorsOriginList}) or never asked about ({@code ignoreOriginList}),
 * and a file to log requests and replies to ({@code apiLogPath}). They are kept as JSON in
 * {@code ~/.kelma-connect/config.json}; an origin allowed in Kelma Review is added to the file.
 */
final class Settings {
    static final int API_VERSION = 6;

    String webBindAddress = "127.0.0.1";
    int webBindPort = 8765;
    String apiKey;
    List<String> webCorsOriginList = new ArrayList<>(List.of("http://localhost"));
    List<String> ignoreOriginList = new ArrayList<>();
    String apiLogPath;

    private final Path file;

    private Settings(Path file) {
        this.file = file;
    }

    static Path defaultFile() {
        return Path.of(System.getProperty("user.home"), ".kelma-connect", "config.json");
    }

    /** The settings in file, or the defaults (written there) when it doesn't exist yet. */
    static Settings load(Path file) throws IOException {
        Settings settings = new Settings(file);
        if (!Files.exists(file)) {
            settings.save();
            return settings;
        }
        Object parsed;
        try {
            parsed = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (Json.ParseException e) {
            throw new IOException(file + ": " + e.getMessage(), e);
        }
        if (!(parsed instanceof Map<?, ?> map)) {
            throw new IOException(file + ": the settings must be a JSON object");
        }
        if (map.get("webBindAddress") instanceof String address && !address.isBlank()) {
            settings.webBindAddress = address.trim();
        }
        if (map.get("webBindPort") != null) {
            settings.webBindPort = (int) Params.integer(map.get("webBindPort"), "webBindPort");
        }
        if (map.get("apiKey") instanceof String key && !key.isEmpty()) {
            settings.apiKey = key;
        }
        settings.webCorsOriginList = strings(map.get("webCorsOriginList"), settings.webCorsOriginList);
        settings.ignoreOriginList = strings(map.get("ignoreOriginList"), settings.ignoreOriginList);
        if (map.get("apiLogPath") instanceof String log && !log.isBlank()) {
            settings.apiLogPath = log;
        }
        return settings;
    }

    private static List<String> strings(Object value, List<String> fallback) {
        if (!(value instanceof List<?> list)) {
            return fallback;
        }
        List<String> strings = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof String string) {
                strings.add(string);
            }
        }
        return strings;
    }

    /** Writes the settings whole: a crash leaves the old file or the new one. */
    synchronized void save() throws IOException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("webBindAddress", webBindAddress);
        json.put("webBindPort", webBindPort);
        json.put("apiKey", apiKey);
        json.put("webCorsOriginList", webCorsOriginList);
        json.put("ignoreOriginList", ignoreOriginList);
        json.put("apiLogPath", apiLogPath);
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), ".config", ".tmp");
        Files.writeString(temp, Json.write(json) + "\n", StandardCharsets.UTF_8);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    boolean requiresKey() {
        return apiKey != null && !apiKey.isEmpty();
    }
}
