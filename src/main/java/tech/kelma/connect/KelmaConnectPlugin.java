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
        try {
            settings = Settings.load(file);
        } catch (IOException | ActionError e) {
            context.log("error", "Can't read " + file + ": " + e.getMessage());
            return;
        }
        origins = new Origins(settings, origin -> context.ask("Let another app use KelmaConnect?",
                origin + " wants to read and add cards in Kelma Review through KelmaConnect. Allow it only if you "
                        + "know this app.",
                List.of(Origins.ALLOW, Origins.NOT_NOW, Origins.NEVER)));
        LegacyApi legacy = new LegacyApi(settings, origins);
        CollectionActions.registerAll(legacy, context.getCollection(), context.getScreens(), context.getAccounts());
        transport = new HttpTransport(settings, origins, legacy);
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
        status.put("settings", file.toString());
        return status;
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
