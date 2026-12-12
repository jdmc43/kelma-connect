package tech.kelma.connect;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Which browser origins may use KelmaConnect. A request without an {@code Origin} header comes from a program on
 * this computer, not a web page, and is allowed. A page or extension that isn't allowed asks with
 * {@code requestPermission}: Kelma Review's plugins can't show a dialog yet, so the origin waits, the plugin says
 * so in its log, and the learner allows it with the "allow" command.
 */
final class Origins {
    private final Settings settings;
    private final Consumer<String> onAsked;
    private final Set<String> waiting = new LinkedHashSet<>();

    Origins(Settings settings, Consumer<String> onAsked) {
        this.settings = settings;
        this.onAsked = onAsked;
    }

    synchronized boolean allows(String origin) {
        List<String> allowed = settings.webCorsOriginList;
        return origin == null || allowed.contains("*") || allowed.contains(origin);
    }

    /** requestPermission from origin: granted when allowed; otherwise denied, and remembered unless ignored. */
    boolean ask(String origin) {
        synchronized (this) {
            if (allows(origin)) {
                return true;
            }
            if (settings.ignoreOriginList.contains(origin) || !waiting.add(origin)) {
                return false;
            }
        }
        onAsked.accept(origin);
        return false;
    }

    synchronized List<String> waiting() {
        return new ArrayList<>(waiting);
    }

    synchronized List<String> allowed() {
        return new ArrayList<>(settings.webCorsOriginList);
    }

    /** Allows every origin that asked, keeping them in the settings. */
    synchronized List<String> allowWaiting() throws IOException {
        List<String> allowed = new ArrayList<>(waiting);
        settings.webCorsOriginList.addAll(allowed);
        settings.save();
        waiting.clear();
        return allowed;
    }
}
