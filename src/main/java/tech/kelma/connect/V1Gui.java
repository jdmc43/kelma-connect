package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaRenderedCard;
import tech.kelma.plugin.KelmaReviewerState;

/**
 * API v1's browser, editors, reviewer and application, over Kelma's screens. Browse edits a note beside its list
 * (the note editor); the Add screen is the one Add editor. The reviewer's state token also covers the side shown.
 * Kelma Review 1.0.33 tells plugins only Browse's shown card and can't sort Browse or read the Add screen.
 */
final class V1Gui {
    /** Kelma has one Add screen, and so one Add editor. */
    static final String ADD_EDITOR = "add";
    /** v1's (and Anki's) sort columns, and Browse's own names, as Browse's columns. */
    private static final Map<String, String> BROWSE_COLUMNS = new java.util.TreeMap<>(Map.ofEntries(
            Map.entry("noteFld", "question"), Map.entry("question", "question"), Map.entry("answer", "answer"),
            Map.entry("deck", "deck"), Map.entry("cardDue", "due"), Map.entry("due", "due"),
            Map.entry("noteCrt", "added"), Map.entry("added", "added"), Map.entry("noteTags", "tags"),
            Map.entry("tags", "tags"), Map.entry("stage", "stage")));

    private final V1Context context;
    private final V1Scheduling scheduling;
    private final V1Cards cards;

    V1Gui(V1Context context, V1Cards cards, V1Scheduling scheduling) {
        this.context = context;
        this.cards = cards;
        this.scheduling = scheduling;
    }

    void registerInto(V1Api api) {
        api.operation("browser.open", this::openBrowser).takes("query", "sort");
        api.read("browser.getSelection", params -> browserState());
        api.operation("browser.select", this::select).takes("cardIds", "noteIds");
        api.operation("editors.openNote", this::openNote).takes("noteId!");
        api.operation("editors.openAdd", this::openAdd).takes("note");
        api.operation("editors.updateDraft", this::updateDraft).takes("editorId!", "patch!", "mode");
        api.read("reviewer.get", params -> reviewerState());
        api.write("reviewer.startTimer", params -> reviewerAct(params, () -> context.screens.restartTimer()))
                .takes("stateToken!");
        api.write("reviewer.showQuestion", params -> side(params, false)).takes("stateToken!");
        api.write("reviewer.showAnswer", params -> side(params, true)).takes("stateToken!");
        api.operation("reviewer.answer", this::answer).takes("stateToken!", "rating!");
        api.write("reviewer.playAudio", params -> reviewerAct(params, () -> context.screens.replayAudio()))
                .takes("stateToken!");
        api.operation("application.navigate", this::navigate).takes("view!", "deck");
        api.operation("application.importFile", params -> {
            String path = params.has("path") ? MediaSources.localPath(params.text("path")).toString() : null;
            return () -> {
                context.screens.importFile(path);
                // Kelma's Import asks the learner what to import; it isn't finished when this returns.
                return Map.of("completed", false);
            };
        }).takes("path");
        api.write("application.exit", params -> {
            Thread quitting = new Thread(() -> {
                try {
                    Thread.sleep(250);
                    context.screens.quit();
                } catch (InterruptedException | RuntimeException ignored) {
                    // Kelma is already closing.
                }
            }, "KelmaConnect exit");
            quitting.setDaemon(true);
            quitting.start();
            return Map.of("accepted", true);
        }).application();
    }

    private Supplier<Object> openBrowser(V1Params params) {
        String query = params.optionalText("query");
        if (query != null) {
            try {
                context.collection.searchCards(query);
            } catch (KelmaPluginException refused) {
                throw V1Error.invalidSearch(refused.getMessage());
            }
        }
        String[] sort = params.has("sort") ? browseSort(params) : null;
        return () -> {
            if (query != null || !"browse".equals(context.screens.current())) {
                context.screens.browse(query == null ? "" : query);
            }
            if (sort != null) {
                try {
                    context.screens.sortBrowse(sort[0], sort[1].equals("ascending"));
                } catch (LinkageError older) {
                    throw V1Error.unsupported("Sorting Browse needs a newer Kelma Review.");
                }
            }
            return browserState();
        };
    }

    /** A {@code Sort} as Kelma's Browse column and direction. */
    private static String[] browseSort(V1Params params) {
        V1Params sort = V1Params.nested(params.raw("sort"), "sort", "column", "direction");
        String column = BROWSE_COLUMNS.get(sort.text("column"));
        if (column == null) {
            throw V1Error.invalidParams("Kelma's Browse sorts by " + String.join(", ", BROWSE_COLUMNS.keySet()) + ".")
                    .with("pointer", "/sort/column");
        }
        String direction = sort.text("direction");
        if (!direction.equals("ascending") && !direction.equals("descending")) {
            throw V1Params.missing("sort/direction", "\"ascending\" or \"descending\"");
        }
        return new String[] {column, direction};
    }

    private Map<String, Object> browserState() {
        boolean open = "browse".equals(context.screens.current());
        List<Long> selected = open ? browseSelection() : List.of();
        List<KelmaCardInfo> found = context.collection.cards(selected);
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("open", open);
        state.put("selectedNoteIds", found.stream().map(card -> String.valueOf(context.ids.note(card.getNoteGuid())))
                .distinct().toList());
        state.put("selectedCardIds", found.stream().map(card -> String.valueOf(context.ids.card(card.getId())))
                .toList());
        return state;
    }

    /** Browse's selected cards; Kelma Review 1.0.33 tells plugins only the one it shows. */
    private List<Long> browseSelection() {
        try {
            return context.screens.browseSelectedCards();
        } catch (LinkageError older) {
            Long shown = context.screens.browseSelection();
            return shown == null ? List.of() : List.of(shown);
        }
    }

    /** Selects the cards asked for, or every card of the notes asked for. */
    private Supplier<Object> select(V1Params params) {
        if (params.has("cardIds") == params.has("noteIds")) {
            throw V1Error.invalidParams("Give cardIds or noteIds.").with("pointer", "/cardIds");
        }
        boolean byNote = params.has("noteIds");
        List<Long> ids = byNote ? params.entityIds("noteIds") : params.entityIds("cardIds");
        return () -> {
            if (!"browse".equals(context.screens.current())) {
                throw V1Error.invalidState("Browse isn't open; open it with browser.open.");
            }
            List<Long> cards = new ArrayList<>();
            for (long id : ids) {
                if (byNote) {
                    context.collection.cards(context.note(id).getCardIds()).stream()
                            .sorted(java.util.Comparator.comparingInt(KelmaCardInfo::getTemplate))
                            .forEach(card -> cards.add(card.getId()));
                } else {
                    cards.add(context.card(id).getId());
                }
            }
            try {
                context.screens.selectInBrowse(cards);
            } catch (LinkageError older) {
                if (!cards.isEmpty()) {
                    context.screens.selectInBrowse(cards.get(0));
                }
            }
            return browserState();
        };
    }

    private Supplier<Object> openNote(V1Params params) {
        long id = params.entityId("noteId");
        KelmaNote note = context.note(id);
        return () -> {
            context.screens.editNote(note.getGuid());
            KelmaNote now = context.note(id);
            List<KelmaCardInfo> noteCards = context.collection.cards(now.getCardIds());
            return editor("note-" + id, "note", id, noteCards.isEmpty() ? null : noteCards.get(0).getDeck(),
                    context.noteTypeById(now.getNoteTypeId()), now.getFields(), now.getTags(), false);
        };
    }

    private Map<String, Object> editor(String id, String kind, Long noteId, String deck, KelmaNoteType type,
            Map<String, String> fields, List<String> tags, boolean dirty) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("id", id);
        state.put("kind", kind);
        state.put("variant", "custom");
        state.put("noteId", noteId == null ? null : String.valueOf(noteId));
        state.put("deck", deck == null ? null : V1Records.deckSummary(deck));
        state.put("noteType", V1Records.summary(Ids.noteType(type.getId()), type.getName()));
        Map<String, String> all = new LinkedHashMap<>();
        type.getFields().forEach(name -> all.put(name, fields.getOrDefault(name, "")));
        state.put("fields", all);
        state.put("tags", tags);
        state.put("dirty", dirty);
        state.put("session", context.session());
        return state;
    }

    /** The Add screen's editor, as the screen shows its note. */
    private Map<String, Object> addEditor(KelmaNewNote draft) {
        boolean dirty = draft.getFields().values().stream().anyMatch(value -> !value.isEmpty())
                || !draft.getTags().isEmpty();
        return editor(ADD_EDITOR, "add", null, draft.getDeck(), context.noteTypeById(draft.getNoteTypeId()),
                draft.getFields(), draft.getTags(), dirty);
    }

    /** The Add screen's note once it shows [expected] (it fills in a moment after it's asked), or as it is. */
    private KelmaNewNote addDraftShowing(KelmaNewNote expected) {
        KelmaNewNote draft = addDraft();
        for (int i = 0; i < 40 && (draft == null || !shows(draft, expected)); i++) {
            sleep();
            draft = addDraft();
        }
        return draft == null ? expected : draft;
    }

    private static boolean shows(KelmaNewNote draft, KelmaNewNote expected) {
        return draft.getNoteTypeId() == expected.getNoteTypeId() && draft.getDeck().equalsIgnoreCase(expected.getDeck())
                && expected.getFields().entrySet().stream()
                        .allMatch(field -> field.getValue().equals(draft.getFields().get(field.getKey())));
    }

    private KelmaNewNote addDraft() {
        try {
            return context.screens.addDraft();
        } catch (LinkageError older) {
            throw V1Error.unsupported("Reading the Add screen needs a newer Kelma Review.");
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private Supplier<Object> openAdd(V1Params params) {
        KelmaNewNote note;
        if (params.has("note")) {
            V1Params given = V1Params.nested(params.raw("note"), "note", "noteType", "deck", "fields", "tags");
            KelmaNoteType type = context.noteType(V1Params.reference(given.raw("noteType"), "note/noteType"));
            KelmaDeck deck = context.deck(V1Params.reference(given.raw("deck"), "note/deck"));
            Map<String, String> fields = given.has("fields")
                    ? V1Params.fieldValues(given.raw("fields"), "note/fields") : Map.of();
            unknownFields(type, fields, "note/fields");
            List<String> tags = given.has("tags") ? V1NoteDrafts.strings(given.raw("tags"), "note/tags") : List.of();
            note = new KelmaNewNote(deck.getName(), type.getId(), fields, tags);
        } else {
            note = null;
        }
        return () -> {
            KelmaNewNote shown = note == null && "add".equals(context.screens.current()) ? addDraft() : null;
            if (shown != null) {
                return addEditor(shown);
            }
            KelmaNewNote opening = note != null ? note : defaultNote();
            context.screens.add(opening);
            try {
                return addEditor(addDraftShowing(opening));
            } catch (V1Error older) {
                return addEditor(opening);
            }
        };
    }

    /** The note the Add screen starts with: the first deck, and Basic (or the first note type). */
    private KelmaNewNote defaultNote() {
        List<KelmaDeck> decks = context.collection.decks();
        List<KelmaNoteType> types = context.collection.noteTypes();
        if (decks.isEmpty() || types.isEmpty()) {
            throw V1Error.invalidState("Kelma needs a deck and a note type to add a note.");
        }
        KelmaNoteType type = types.stream().filter(each -> each.getName().equals("Basic")).findFirst()
                .orElse(types.get(0));
        return new KelmaNewNote(decks.get(0).getName(), type.getId(), Map.of(), List.of());
    }

    private static void unknownFields(KelmaNoteType type, Map<String, String> fields, String at) {
        for (String name : fields.keySet()) {
            if (!type.getFields().contains(name)) {
                throw V1Error.invalidParams("The note type has no field named " + name + ".")
                        .with("pointer", "/" + at + "/" + name);
            }
        }
    }

    /** Changes the Add screen's note: replace sets the fields and tags given; append adds to them. */
    private Supplier<Object> updateDraft(V1Params params) {
        String id = params.text("editorId");
        if (!id.equals(ADD_EDITOR)) {
            throw V1Error.notFound("No editor " + id + ": the Add screen's editor is \"add\".");
        }
        String mode = params.has("mode") ? params.text("mode") : "replace";
        if (!mode.equals("replace") && !mode.equals("append")) {
            throw V1Params.missing("mode", "\"replace\" or \"append\"");
        }
        V1Params patch = V1Params.nested(params.raw("patch"), "patch", "deck", "noteType", "fields", "tags");
        KelmaNewNote draft = addDraft();
        if (draft == null) {
            throw V1Error.notFound("The Add screen isn't open; open it with editors.openAdd.");
        }
        KelmaNoteType type = patch.has("noteType")
                ? context.noteType(V1Params.reference(patch.raw("noteType"), "patch/noteType"))
                : context.noteTypeById(draft.getNoteTypeId());
        String deck = patch.has("deck") ? context.deck(V1Params.reference(patch.raw("deck"), "patch/deck")).getName()
                : draft.getDeck();
        Map<String, String> fields = patch.has("fields") ? V1Params.fieldValues(patch.raw("fields"), "patch/fields")
                : Map.of();
        unknownFields(type, fields, "patch/fields");
        List<String> tags = patch.has("tags") ? V1NoteDrafts.strings(patch.raw("tags"), "patch/tags") : List.of();
        boolean append = mode.equals("append");
        return () -> {
            KelmaNewNote change = new KelmaNewNote(deck, type.getId(), fields, tags);
            if (!context.screens.fillAdd(change, append)) {
                throw V1Error.notFound("The Add screen isn't open any more.");
            }
            Map<String, String> expected = new LinkedHashMap<>(draft.getFields());
            fields.forEach((name, value) -> expected.merge(name, value, (old, added) -> append ? old + added : added));
            return addEditor(addDraftShowing(new KelmaNewNote(deck, type.getId(), expected, tags)));
        };
    }

    /** The reviewer's card and side, or null when it isn't showing a card. */
    private record Showing(KelmaReviewerState reviewer, KelmaCardInfo card, long number) {
        String side() {
            return reviewer.getAnswerShown() ? "answer" : "question";
        }
    }

    private Showing showing() {
        KelmaReviewerState reviewer = context.screens.reviewer();
        if (reviewer == null || reviewer.getCardId() == null) {
            return null;
        }
        List<KelmaCardInfo> found = context.collection.cards(List.of(reviewer.getCardId()));
        return found.isEmpty() ? null : new Showing(reviewer, found.get(0), context.ids.card(found.get(0).getId()));
    }

    private String token(Showing showing) {
        return scheduling.token(showing.card()) + "-" + showing.side().charAt(0);
    }

    private Map<String, Object> reviewerState() {
        Showing showing = showing();
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("active", showing != null);
        if (showing == null) {
            state.put("card", null);
            state.put("rendered", null);
            state.put("side", "none");
            state.put("stateToken", null);
            state.put("answers", List.of());
        } else {
            KelmaRenderedCard rendered = context.collection.render(showing.card().getId());
            state.put("card", cards.record(showing.card()));
            state.put("rendered", rendered == null ? null : V1Cards.rendered(showing.number(), rendered));
            state.put("side", showing.side());
            state.put("stateToken", token(showing));
            state.put("answers", scheduling.predictions(showing.card().getId()));
        }
        state.put("source", "reviewer");
        return state;
    }

    /** The reviewer's card, when [params]' token still matches what it shows. */
    private Showing current(V1Params params) {
        Showing showing = showing();
        if (showing == null) {
            throw V1Error.invalidState("The reviewer isn't showing a card.");
        }
        if (!token(showing).equals(params.text("stateToken"))) {
            throw V1Error.conflict("The reviewer changed since reviewer.get; get its state again.");
        }
        return showing;
    }

    private Map<String, Object> reviewerAct(V1Params params, Supplier<Boolean> act) {
        current(params);
        if (!act.get()) {
            throw V1Error.invalidState("The reviewer can't do that now.");
        }
        return V1Context.ack(true);
    }

    private Map<String, Object> side(V1Params params, boolean answer) {
        Showing showing = current(params);
        if (showing.reviewer().getAnswerShown() == answer) {
            return V1Context.ack(false);
        }
        boolean done = answer ? context.screens.showAnswer() : context.screens.showQuestion();
        if (!done) {
            throw V1Error.invalidState("The reviewer can't do that now.");
        }
        return V1Context.ack(true);
    }

    private Supplier<Object> answer(V1Params params) {
        int rating = V1Scheduling.rating(params.raw("rating"), "rating");
        params.text("stateToken");
        return () -> {
            Showing showing = current(params);
            if (!showing.reviewer().getAnswerShown()) {
                throw V1Error.invalidState("Show the answer before answering.");
            }
            return scheduling.answered(showing.number(), showing.card(), () -> {
                if (!context.screens.answer(rating)) {
                    throw V1Error.invalidState("The reviewer can't answer now.");
                }
            });
        };
    }

    private Supplier<Object> navigate(V1Params params) {
        String view = params.text("view");
        if (!List.of("deckBrowser", "deckOverview", "review").contains(view)) {
            throw V1Params.missing("view", "\"deckBrowser\", \"deckOverview\" or \"review\"");
        }
        if (view.equals("deckBrowser") == params.has("deck")) {
            throw V1Error.invalidParams(view.equals("deckBrowser") ? "The deck browser takes no deck."
                    : view + " needs a deck.").with("pointer", "/deck");
        }
        KelmaDeck deck = params.has("deck") ? context.deck(params.reference("deck")) : null;
        return () -> {
            String screen = context.screens.current();
            if (deck == null) {
                if (screen.equals("decks")) {
                    return V1Context.ack(false);
                }
                context.screens.deckList();
                return V1Context.ack(true);
            }
            boolean study = view.equals("review");
            KelmaReviewerState reviewer = context.screens.reviewer();
            boolean there = reviewer != null && deck.getName().equals(reviewer.getDeck())
                    && screen.equals(study ? "review" : "deck-overview");
            context.openedDeck = deck.getName();
            if (there) {
                return V1Context.ack(false);
            }
            boolean opened = study ? context.screens.study(deck.getName())
                    : context.screens.deckOverview(deck.getName());
            if (!opened) {
                throw V1Error.notFound("No deck " + deck.getName() + ".");
            }
            return V1Context.ack(true);
        };
    }
}
