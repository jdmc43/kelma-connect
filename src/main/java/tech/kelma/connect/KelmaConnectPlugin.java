package tech.kelma.connect;

import java.io.IOException;
import java.io.InputStream;
import java.net.BindException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaPlugin;
import tech.kelma.plugin.KelmaPluginContext;

/**
 * KelmaConnect: Anki-Connect's API for Kelma Review, so tools made for Anki-Connect (asbplayer, Yomitan and others)
 * work with Kelma Review on this computer. It listens where Anki-Connect does, http://127.0.0.1:8765.
 */
public final class KelmaConnectPlugin implements KelmaPlugin {
    private HttpTransport transport;
    private Settings settings;
    private Origins origins;

    @Override
    public void start(KelmaPluginContext context) {
        Path file = Settings.defaultFile();
        context.registerCommand(context.getPluginId() + ".status", "KelmaConnect: status", arguments -> status(file));
        context.registerCommand(context.getPluginId() + ".allow", "KelmaConnect: allow the app that asked",
                arguments -> allowWaiting(context));
        try {
            settings = Settings.load(file);
        } catch (IOException | ActionError e) {
            context.log("error", "Can't read " + file + ": " + e.getMessage());
            return;
        }
        origins = new Origins(settings, origin -> context.log("warn", origin + " asked to use KelmaConnect. To allow "
                + "it, run \"KelmaConnect: allow the app that asked\" from Cmd/Ctrl+K."));
        transport = new HttpTransport(settings, origins, new LegacyApi(settings, origins));
        try {
            transport.start();
            context.log("info", "KelmaConnect " + version() + " is listening on " + address() + ".");
        } catch (BindException e) {
            transport = null;
            context.log("error", address() + " is in use. If Anki with Anki-Connect is open, close it; or set "
                    + "webBindPort in " + file + ". Then turn KelmaConnect off and on in the plugin list.");
        } catch (IOException e) {
            transport = null;
            context.log("error", "KelmaConnect can't listen on " + address() + ": " + e.getMessage());
        }
    }

    @Override
    public void stop() {
        if (transport != null) {
            transport.close();
            transport = null;
        }
    }

    private String address() {
        return "http://" + settings.webBindAddress + ":" + settings.webBindPort;
    }

    private Map<String, Object> status(Path file) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("version", version());
        status.put("listening", transport != null ? address() : null);
        status.put("allowedOrigins", origins != null ? origins.allowed() : List.of());
        status.put("waitingOrigins", origins != null ? origins.waiting() : List.of());
        status.put("settings", file.toString());
        return status;
    }

    private Object allowWaiting(KelmaPluginContext context) {
        if (origins == null) {
            return List.of();
        }
        try {
            List<String> allowed = origins.allowWaiting();
            context.log("info", allowed.isEmpty() ? "No app is waiting to be allowed." : "Allowed " + allowed + ".");
            return allowed;
        } catch (IOException e) {
            context.log("error", "Can't save the allowed apps: " + e.getMessage());
            return List.of();
        }
    }

    /** The plugin's version, from its own manifest. */
    static String version() {
        try (InputStream in = KelmaConnectPlugin.class.getResourceAsStream("/kelma-plugin.json")) {
            if (in != null && Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)) instanceof Map<?, ?> m
                    && m.get("version") instanceof String version) {
                return version;
            }
        } catch (IOException | Json.ParseException e) {
            // Fall through: the version is only shown.
        }
        return "unknown";
    }
}
