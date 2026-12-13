package tech.kelma.connect;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaReview;
import tech.kelma.plugin.KelmaStudyDay;

/**
 * API v1's profiles, collection, review history and statistics. Profiles are Kelma's accounts on this device;
 * switching one restarts KelmaConnect with the other account's collection, so the operation is finished by the
 * KelmaConnect that starts then (handed over in a JVM-wide property). Kelma has no filtered decks, so a card's home
 * deck is its deck.
 */
final class V1Collection {
    private static final String SWITCH_HANDOFF = "tech.kelma.connect.switch";
    private static final long SWITCH_DELAY_MILLIS = 250;
    private static final long SWITCH_WAIT_MILLIS = 30_000;

    private final V1Context context;

    V1Collection(V1Context context) {
        this.context = context;
    }

    void registerInto(V1Api api) {
        V1Collection self = this;
        api.read("profiles.list", params -> self.profiles()).application();
        api.read("profiles.getActive", params -> {
            String active = context.profiles.activeProfile();
            return active == null ? null : Map.of("name", active);
        }).application();
        api.operation("profiles.switch", self::switchProfile).takes("name!").application();
        api.read("collection.get", params -> self.collection());
        api.operation("collection.sync", params -> {
            params.bool("includeMedia", true);
            return self::sync;
        }).takes("includeMedia");
        api.operation("collection.undo", params -> self::undo);
        api.read("reviews.list", self::reviews)
                .takes("cardIds", "deck", "includeChildren", "membership", "afterId", "includeManual", "limit",
                        "cursor");
        api.read("reviews.getLatestId", self::latestReview).takes("deck", "cardIds", "membership");
        api.read("statistics.getToday", params -> self.today());
        api.read("statistics.getReviewDays", params -> self.reviewDays());
        api.read("statistics.getSummary", self::summary).takes("deck");
        self.adoptSwitch();
    }

    private List<Map<String, Object>> profiles() {
        return context.profiles.profiles().stream().map(profile -> Map.<String, Object>of("name", profile.name()))
                .toList();
    }

    Map<String, Object> collection() {
        Map<String, Object> collection = new LinkedHashMap<>();
        collection.put("profile", context.profileName());
        collection.put("session", context.session());
        collection.put("scheduler", "fsrs");
        return collection;
    }

    private Supplier<Object> switchProfile(V1Params params) {
        String name = params.text("name");
        AccountActions.Profile profile = context.profiles.profiles().stream()
                .filter(each -> each.name().equals(name)).findFirst()
                .orElseThrow(() -> V1Error.notFound("No profile named " + name + "."));
        return () -> {
            if (profile.account().equals(context.accounts.active())) {
                return collection();
            }
            String[] operation = context.operations.current();
            if (operation != null) {
                System.setProperty(SWITCH_HANDOFF, operation[0] + "\t" + operation[1] + "\t" + name);
            }
            try {
                Thread.sleep(SWITCH_DELAY_MILLIS);
                if (!context.accounts.switchTo(profile.account())) {
                    System.clearProperty(SWITCH_HANDOFF);
                    throw V1Error.notFound("No profile named " + name + ".");
                }
                Thread.sleep(SWITCH_WAIT_MILLIS);
            } catch (InterruptedException stopped) {
                // Kelma stopped this KelmaConnect to switch; the next one finishes the operation.
                Thread.currentThread().interrupt();
                throw V1Error.busy("Kelma Review is switching accounts.");
            }
            System.clearProperty(SWITCH_HANDOFF);
            throw V1Error.busy("Kelma Review didn't switch accounts.");
        };
    }

    /** Finishes the switch an earlier KelmaConnect started, if this one started because of it. */
    private void adoptSwitch() {
        String handoff = System.getProperty(SWITCH_HANDOFF);
        if (handoff == null) {
            return;
        }
        System.clearProperty(SWITCH_HANDOFF);
        String[] parts = handoff.split("\t", 3);
        if (parts.length < 3) {
            return;
        }
        boolean switched = parts[2].equals(context.profiles.activeProfile());
        context.operations.adopt(parts[0], "profiles.switch", context.session(), Long.parseLong(parts[1]),
                switched ? collection() : null,
                switched ? null : V1Error.busy("Kelma Review opened another account."));
    }

    private Object sync() {
        if (context.accounts.active() == null) {
            throw V1Error.authenticationRequired("Sign in to a Kelma account to sync.");
        }
        try {
            context.accounts.sync();
        } catch (KelmaPluginException failed) {
            throw V1Error.io(failed.getMessage());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("collectionComplete", true);
        result.put("mediaComplete", true);
        return result;
    }

    /**
     * Kelma's Undo for plugins: the newest of KelmaConnect's own changes and the answers given since it started.
     * Kelma Review 1.0.33 has only the reviewer's Undo, for the last answer.
     */
    private Object undo() {
        String undone;
        try {
            undone = context.collection.undo();
        } catch (LinkageError older) {
            undone = context.screens.undo() ? "Answer" : null;
        }
        if (undone == null) {
            throw V1Error.invalidState("There is nothing to undo.");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("label", "Undo " + undone.toLowerCase(java.util.Locale.ROOT));
        result.put("changed", true);
        return result;
    }

    /** The cards a reviews selector means, as Kelma's ids; null for all history. */
    private List<Long> selectedCards(V1Params params) {
        if (params.has("cardIds") && params.has("deck")) {
            throw V1Error.invalidParams("Give cardIds or deck, not both.").with("pointer", "/deck");
        }
        String membership = params.optionalText("membership");
        if (membership != null && !membership.equals("current") && !membership.equals("home")) {
            throw V1Params.missing("membership", "\"current\" or \"home\"");
        }
        if (params.has("cardIds")) {
            return context.lookups.cardIds(params.entityIds("cardIds"));
        }
        if (params.has("deck")) {
            KelmaDeck deck = context.deck(params.reference("deck"));
            return deckCards(deck.getName(), params.bool("includeChildren", false)).stream()
                    .map(KelmaCardInfo::getId).toList();
        }
        params.bool("includeChildren", false);
        return null;
    }

    /** The cards in [deck], with its subdecks or without. */
    List<KelmaCardInfo> deckCards(String deck, boolean children) {
        List<Long> found = context.collection.searchCards("\"deck:" + NoteInput.escape(deck) + "\"");
        return context.collection.cards(found).stream()
                .filter(card -> children || card.getDeck().equalsIgnoreCase(deck)).toList();
    }

    private List<KelmaReview> history(V1Params params) {
        List<Long> cards = selectedCards(params);
        Long after = params.optionalEntityId("afterId");
        List<KelmaReview> reviews = cards == null
                ? context.collection.reviewsSince(after == null ? 0 : after)
                : context.collection.reviews(cards);
        boolean manual = params.bool("includeManual", true);
        return reviews.stream()
                .filter(review -> after == null || review.getId() > after)
                .filter(review -> manual || !"manual".equals(review.getKind()))
                .sorted(Comparator.comparingLong(KelmaReview::getId)).toList();
    }

    private Map<String, Object> reviews(V1Params params) {
        int limit = (int) params.integer("limit", 100, 1, 1000);
        String cursor = params.has("cursor") ? params.text("cursor") : null;
        String key = "reviews.list " + context.session() + " " + new java.util.TreeMap<>(params.asMap()).entrySet()
                .stream().filter(entry -> !entry.getKey().equals("cursor")).toList();
        List<KelmaReview> first = new ArrayList<>();
        Cursors.Page page = context.cursors.page(key, cursor, limit, () -> {
            first.addAll(history(params));
            return first.stream().map(KelmaReview::getId).toList();
        });
        List<KelmaReview> items = page.continued() ? reread(page.ids()) : first.subList(0, page.ids().size());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items.stream().map(review -> V1Records.review(context.ids, review)).toList());
        result.put("nextCursor", page.nextCursor());
        return result;
    }

    /** The reviews with these ids, still in the collection, in order. */
    private List<KelmaReview> reread(List<Long> reviewIds) {
        if (reviewIds.isEmpty()) {
            return List.of();
        }
        Set<Long> wanted = new HashSet<>(reviewIds);
        return context.collection.reviewsSince(reviewIds.get(0) - 1).stream()
                .filter(review -> wanted.contains(review.getId()))
                .sorted(Comparator.comparingLong(KelmaReview::getId)).toList();
    }

    private Map<String, Object> latestReview(V1Params params) {
        List<Long> cards = selectedCards(params);
        List<KelmaReview> reviews = cards == null ? context.collection.reviewsSince(0)
                : context.collection.reviews(cards);
        Long latest = reviews.stream().map(KelmaReview::getId).max(Long::compare).orElse(null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", latest == null ? null : String.valueOf(latest));
        return result;
    }

    /** Today's answers, by the learner's study day (Kelma Review 1.0.33 doesn't tell plugins it: local midnight). */
    private Map<String, Object> today() {
        String day;
        long next;
        try {
            KelmaStudyDay studyDay = context.collection.studyDay();
            day = studyDay.getDate();
            next = studyDay.getNextDayAtMillis();
        } catch (LinkageError older) {
            ZoneId zone = ZoneId.systemDefault();
            LocalDate date = LocalDate.now(zone);
            day = date.toString();
            next = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", context.collection.reviewedToday());
        result.put("day", day);
        result.put("nextDayAt", V1Records.timestamp(next));
        return result;
    }

    private List<Map<String, Object>> reviewDays() {
        List<Map<String, Object>> days = new ArrayList<>();
        new java.util.TreeMap<>(context.collection.reviewedByDay()).descendingMap().forEach((day, count) -> {
            if (count > 0) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("day", day);
                entry.put("count", count);
                days.add(entry);
            }
        });
        return days;
    }

    private Map<String, Object> summary(V1Params params) {
        List<KelmaCardInfo> cards = params.has("deck")
                ? deckCards(context.deck(params.reference("deck")).getName(), true)
                : context.collection.cards(context.collection.searchCards(""));
        Set<String> notes = new HashSet<>();
        int fresh = 0;
        int learning = 0;
        int review = 0;
        int suspended = 0;
        for (KelmaCardInfo card : cards) {
            notes.add(card.getNoteGuid());
            if (card.getSuspended()) {
                suspended++;
            } else if ("review".equals(card.getPhase())) {
                review++;
            } else if ("learning".equals(card.getPhase()) || "relearning".equals(card.getPhase())) {
                learning++;
            } else {
                fresh++;
            }
        }
        List<KelmaReview> reviews = params.has("deck")
                ? context.collection.reviews(cards.stream().map(KelmaCardInfo::getId).toList())
                : context.collection.reviewsSince(0);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("cardCount", cards.size());
        summary.put("noteCount", notes.size());
        summary.put("reviewCount", reviews.size());
        summary.put("reviewTimeMs", reviews.stream().mapToLong(each -> Math.max(0, each.getTakenMillis())).sum());
        summary.put("newCount", fresh);
        summary.put("learningCount", learning);
        summary.put("reviewCardCount", review);
        summary.put("suspendedCount", suspended);
        return summary;
    }
}
