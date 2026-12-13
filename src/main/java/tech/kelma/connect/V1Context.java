package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaAccounts;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaPreset;
import tech.kelma.plugin.KelmaScreens;

/**
 * What API v1's methods share: Kelma's collection, screens and accounts, the numbers clients know things by
 * ({@link Ids}), the collection session, long-running operations and search cursors, and resolving references.
 */
final class V1Context {
    final Lookups lookups;
    final KelmaCollection collection;
    final Ids ids;
    final KelmaScreens screens;
    final KelmaAccounts accounts;
    final AccountActions profiles;
    final Origins origins;
    final Settings settings;
    final Operations operations = new Operations();
    final Cursors cursors = new Cursors();
    /** The deck last opened through API v1, for {@code scheduling.getQueue} when the reviewer isn't showing. */
    volatile String openedDeck;

    V1Context(Lookups lookups, KelmaScreens screens, KelmaAccounts accounts, Origins origins, Settings settings) {
        this.lookups = lookups;
        this.collection = lookups.collection;
        this.ids = lookups.ids;
        this.screens = screens;
        this.accounts = accounts;
        this.profiles = new AccountActions(lookups, accounts);
        this.origins = origins;
        this.settings = settings;
    }

    /**
     * The collection session: one per open account. Switching accounts restarts KelmaConnect with the other
     * collection, so a session from before then is stale.
     */
    String session() {
        String profile = activeProfile();
        return "kelma-" + Long.toString(Ids.of(profile == null ? "(no account)" : "account:" + profile), 36);
    }

    String profileName() {
        String profile = activeProfile();
        return profile == null ? "Kelma Review" : profile;
    }

    /** The open account's profile name; null without one, or when Kelma can't say. */
    private String activeProfile() {
        try {
            return profiles.activeProfile();
        } catch (tech.kelma.plugin.KelmaPluginException unavailable) {
            return null;
        }
    }

    /** A collection method's {@code session}, when given, must be the current one. */
    void checkSession(V1Params params) {
        if (params.has("session")) {
            Object session = params.raw("session");
            if (!(session instanceof String text) || text.isEmpty()) {
                throw V1Params.missing("session", "a session from collection.get");
            }
            if (!text.equals(session())) {
                throw V1Error.staleSession();
            }
        }
    }

    /** The deck being studied: the reviewer's, else the one last opened with {@code application.navigate}. */
    String currentDeck() {
        tech.kelma.plugin.KelmaReviewerState reviewer = screens.reviewer();
        if (reviewer != null && reviewer.getDeck() != null) {
            return reviewer.getDeck();
        }
        String opened = openedDeck;
        if (opened != null && collection.decks().stream().anyMatch(deck -> deck.getName().equals(opened))) {
            return opened;
        }
        throw V1Error.invalidState("No deck is being studied: open one with application.navigate.");
    }

    KelmaDeck deck(V1Params.Reference reference) {
        for (KelmaDeck deck : collection.decks()) {
            boolean matches = reference.id() != null ? Ids.of(deck.getName()) == reference.id()
                    : deck.getName().equals(reference.name());
            if (matches) {
                return deck;
            }
        }
        throw V1Error.notFound("No deck " + reference + ".");
    }

    KelmaNoteType noteType(V1Params.Reference reference) {
        for (KelmaNoteType type : collection.noteTypes()) {
            boolean matches = reference.id() != null ? Ids.noteType(type.getId()) == reference.id()
                    : type.getName().equals(reference.name());
            if (matches) {
                return type;
            }
        }
        throw V1Error.notFound("No note type " + reference + ".");
    }

    /** The note type with Kelma's id [kelmaId]. */
    KelmaNoteType noteTypeById(long kelmaId) {
        return noteType(new V1Params.Reference(Ids.noteType(kelmaId), null));
    }

    KelmaPreset preset(V1Params.Reference reference) {
        for (KelmaPreset preset : collection.presets()) {
            boolean matches = reference.id() != null ? Ids.of(preset.getId()) == reference.id()
                    : preset.getName().equals(reference.name());
            if (matches) {
                return preset;
            }
        }
        throw V1Error.notFound("No deck preset " + reference + ".");
    }

    /** The note a client's id means. */
    KelmaNote note(long id) {
        String guid = ids.noteGuid(id, () -> collection.searchNotes(""));
        List<KelmaNote> found = guid == null ? List.of() : collection.notes(List.of(guid));
        if (found.isEmpty()) {
            throw V1Error.notFound("No note " + id + ".").with("id", String.valueOf(id));
        }
        return found.get(0);
    }

    /** The notes clients' ids mean, by id (missing ones left out). */
    Map<Long, KelmaNote> notes(List<Long> noteIds) {
        List<String> guids = lookups.guids(noteIds);
        Map<String, KelmaNote> byGuid = lookups.notesByGuid(guids);
        Map<Long, KelmaNote> notes = new LinkedHashMap<>();
        for (int i = 0; i < noteIds.size(); i++) {
            KelmaNote note = guids.get(i) == null ? null : byGuid.get(guids.get(i));
            if (note != null) {
                notes.put(noteIds.get(i), note);
            }
        }
        return notes;
    }

    KelmaCardInfo card(long number) {
        KelmaCardInfo card = lookups.cardsByNumber(List.of(number)).get(number);
        if (card == null) {
            throw V1Error.notFound("No card " + number + ".").with("id", String.valueOf(number));
        }
        return card;
    }

    String noteTypeName(long id) {
        return collection.noteTypes().stream().filter(type -> type.getId() == id).map(KelmaNoteType::getName)
                .findFirst().orElse("");
    }

    /** Runs Kelma's work, giving Kelma's refusal as the error of its kind. */
    static <T> T kelma(java.util.function.Supplier<T> work) {
        try {
            return work.get();
        } catch (tech.kelma.plugin.KelmaPluginException refused) {
            String message = refused.getMessage();
            throw switch (refused.getKind()) {
                case NotFound -> V1Error.notFound(message);
                case Invalid -> V1Error.validationFailed(message);
                case NotAllowed -> V1Error.unsupported(message);
                case Unavailable -> V1Error.invalidState(message);
            };
        } catch (ActionError refused) {
            throw V1Error.validationFailed(refused.getMessage());
        }
    }

    /** One bulk item: its result, or its error, beside its index. */
    static Map<String, Object> item(int index, java.util.function.Supplier<Object> work) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("index", index);
        try {
            item.put("result", kelma(work));
        } catch (V1Error failed) {
            item.put("error", failed.toJson());
        }
        return item;
    }

    /** A bulk method's items for [ids]: each id's work runs once, and a repeated id repeats its outcome. */
    static Map<String, Object> each(List<Long> ids, java.util.function.LongFunction<Object> work) {
        Map<Long, Map<String, Object>> outcomes = new java.util.HashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            Map<String, Object> item = new LinkedHashMap<>(outcomes.computeIfAbsent(ids.get(i),
                    id -> item(0, () -> work.apply(id))));
            item.put("index", i);
            items.add(item);
        }
        return items(items);
    }

    static Map<String, Object> items(List<Map<String, Object>> items) {
        return Map.of("items", items);
    }

    static Map<String, Object> ack(boolean changed) {
        return Map.of("changed", changed);
    }

    static List<String> idStrings(List<Long> ids) {
        List<String> strings = new ArrayList<>();
        ids.forEach(id -> strings.add(String.valueOf(id)));
        return strings;
    }
}
