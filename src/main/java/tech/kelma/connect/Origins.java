package tech.kelma.connect;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which browser origins may use KelmaConnect. A request without an {@code Origin} header comes from a program on
 * this computer, not a web page, and is allowed. A page or extension that isn't allowed asks with
 * {@code requestPermission}, and the learner answers in Kelma's dialog: Allow (kept in {@code webCorsOriginList}),
 * Not now, or Never (kept in {@code ignoreOriginList}, so it isn't asked again).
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
