package tech.kelma.connect;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which browser origins may use KelmaConnect. A request without an {@code Origin} header comes from a program on
 * this computer, not a web page, and is allowed. For a page or extension that isn't allowed, the learner answers in
 * Kelma's dialog: Allow (kept in {@code webCorsOriginList}), Not now, or Never (kept in {@code ignoreOriginList}, so
 * it isn't asked again). Apps that ask with {@code requestPermission} (Yomitan) wait for the answer; apps that just
 * call (asbplayer) are told to answer in Kelma Review and try again, and the dialog opens at once.
 */
final class Origins {
    static final String ALLOW = "Allow";
    static final String NOT_NOW = "Not now";
    static final String NEVER = "Never";

    /** Asks the learner whether [origin] may use KelmaConnect, and waits: {@link #ALLOW}, {@link #NEVER}, or else. */
    @FunctionalInterface
    interface Learner {
        String ask(String origin);
    }

    private final Settings settings;
    private final Learner learner;
    private final Map<String, CompletableFuture<Boolean>> asking = new ConcurrentHashMap<>();

    Origins(Settings settings, Learner learner) {
        this.settings = settings;
        this.learner = learner;
    }

    synchronized boolean allows(String origin) {
        List<String> allowed = settings.webCorsOriginList;
        return origin == null || allowed.contains("*") || allowed.contains(origin);
    }

    /** requestPermission from [origin]: granted when allowed, else the learner decides; asked once at a time. */
    boolean ask(String origin) {
        synchronized (this) {
            if (allows(origin)) {
                return true;
            }
            if (settings.ignoreOriginList.contains(origin)) {
                return false;
            }
        }
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        CompletableFuture<Boolean> asked = asking.putIfAbsent(origin, answer);
        if (asked != null) {
            return asked.join();
        }
        boolean allowed = false;
        try {
            String choice = learner.ask(origin);
            allowed = ALLOW.equals(choice);
            if (allowed || NEVER.equals(choice)) {
                remember(origin, allowed);
            }
        } catch (RuntimeException couldNotAsk) {
            allowed = false;
        } finally {
            answer.complete(allowed);
            asking.remove(origin);
        }
        return allowed;
    }

    /**
     * A call from [origin], which isn't allowed: opens Kelma's dialog (unless it is open, or the learner said Never)
     * without waiting for it, and says what to do, for the app to show.
     */
    String refuse(String origin) {
        synchronized (this) {
            if (settings.ignoreOriginList.contains(origin)) {
                return "Kelma Review doesn't let " + origin + " use KelmaConnect (you chose Never). Remove it from "
                        + "ignoreOriginList in ~/.kelma-connect/config.json to be asked again.";
            }
        }
        if (!asking.containsKey(origin)) {
            Thread asker = new Thread(() -> ask(origin), "kelma-connect-ask");
            asker.setDaemon(true);
            asker.start();
        }
        return "Kelma Review is asking whether " + origin + " may use KelmaConnect. Choose Allow there, then try "
                + "again.";
    }

    private synchronized void remember(String origin, boolean allowed) {
        (allowed ? settings.webCorsOriginList : settings.ignoreOriginList).add(origin);
        try {
            settings.save();
        } catch (IOException e) {
            // Allowed for now all the same; the next start asks again.
        }
    }

    synchronized List<String> allowed() {
        return new ArrayList<>(settings.webCorsOriginList);
    }
}
