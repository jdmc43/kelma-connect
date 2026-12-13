package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
 * API v1's browser, editors, reviewer and application, over Kelma's screens. Kelma's Browse selects one card at a
 * time, and edits a note beside it (the note editor); the Add screen doesn't tell plugins its draft, so an editor's
 * state is what KelmaConnect last put there. The reviewer's state token also covers the side shown.
 */
final class V1Gui {
    private final V1Context context;
    private final V1Scheduling scheduling;
    private final V1Cards cards;
    /** The Add draft KelmaConnect last filled, and its editor id. */
    private volatile Map<String, Object> addDraft;
    private int editors;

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
        if (params.has("sort")) {
            throw V1Error.unsupported("Kelma's Browse is sorted with its column headers; plugins can't sort it.");
        }
        String query = params.optionalText("query");
        if (query != null) {
            try {
                context.collection.searchCards(query);
            } catch (KelmaPluginException refused) {
                throw V1Error.invalidSearch(refused.getMessage());
            }
        }
        return () -> {
            if (query != null || !"browse".equals(context.screens.current())) {
                context.screens.browse(query == null ? "" : query);
            }
            return browserState();
        };
    }

    private Map<String, Object> browserState() {
        boolean open = "browse".equals(context.screens.current());
        Long selected = open ? context.screens.browseSelection() : null;
        List<KelmaCardInfo> found = selected == null ? List.of() : context.collection.cards(List.of(selected));
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("open", open);
        state.put("selectedNoteIds", found.stream().map(card -> String.valueOf(context.ids.note(card.getNoteGuid())))
                .toList());
        state.put("selectedCardIds", found.stream().map(card -> String.valueOf(context.ids.card(card.getId())))
                .toList());
        return state;
    }

    /** Selects the first card asked for (or the first card of the first note): Browse selects one at a time. */
    private Supplier<Object> select(V1Params params) {
        if (params.has("cardIds") == params.has("noteIds")) {
            throw V1Error.invalidParams("Give cardIds or noteIds.").with("pointer", "/cardIds");
        }
        List<Long> ids = params.has("cardIds") ? params.entityIds("cardIds") : params.entityIds("noteIds");
        boolean byNote = params.has("noteIds");
        return () -> {
            if (!"browse".equals(context.screens.current())) {
                throw V1Error.invalidState("Browse isn't open; open it with browser.open.");
            }
            if (!ids.isEmpty()) {
                long card = byNote ? firstCard(context.note(ids.get(0))) : context.card(ids.get(0)).getId();
                context.screens.selectInBrowse(card);
            }
            return browserState();
        };
    }

    private long firstCard(KelmaNote note) {
        return context.collection.cards(note.getCardIds()).stream()
                .min(java.util.Comparator.comparingInt(KelmaCardInfo::getTemplate)).map(KelmaCardInfo::getId)
                .orElseThrow(() -> V1Error.invalidState("The note has no cards to show in Browse."));
    }

    private Supplier<Object> openNote(V1Params params) {
        long id = params.entityId("noteId");
        KelmaNote note = context.note(id);
        return () -> {
            context.screens.editNote(note.getGuid());
            KelmaNote now = context.note(id);
            List<KelmaCardInfo> noteCards = context.collection.cards(now.getCardIds());
            return editor("note-" + id, "note", id, noteCards.isEmpty() ? null : noteCards.get(0).getDeck(),
                    context.noteTypeById(now.getNoteTypeId()), now.getFields(),
                    now.getTags(), false);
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

    private Supplier<Object> openAdd(V1Params params) {
        KelmaDeck deck;
        KelmaNoteType type;
        Map<String, String> fields = Map.of();
        List<String> tags = List.of();
        if (params.has("note")) {
            V1Params note = V1Params.nested(params.raw("note"), "note", "noteType", "deck", "fields", "tags");
            type = context.noteType(V1Params.reference(note.raw("noteType"), "note/noteType"));
            deck = context.deck(V1Params.reference(note.raw("deck"), "note/deck"));
            fields = note.has("fields") ? V1Params.fieldValues(note.raw("fields"), "note/fields") : Map.of();
            tags = note.has("tags") ? V1NoteDrafts.strings(note.raw("tags"), "note/tags") : List.of();
            unknownFields(type, fields, "note/fields");
        } else {
            List<KelmaDeck> decks = context.collection.decks();
            List<KelmaNoteType> types = context.collection.noteTypes();
            if (decks.isEmpty() || types.isEmpty()) {
                throw V1Error.invalidState("Kelma needs a deck and a note type to add a note.");
            }
            deck = decks.get(0);
            type = types.stream().filter(each -> each.getName().equals("Basic")).findFirst().orElse(types.get(0));
        }
        KelmaDeck chosenDeck = deck;
        KelmaNoteType chosenType = type;
        Map<String, String> chosenFields = fields;
        List<String> chosenTags = tags;
        return () -> {
            context.screens.add(new KelmaNewNote(chosenDeck.getName(), chosenType.getId(), chosenFields, chosenTags));
            synchronized (this) {
                editors++;
                boolean dirty = chosenFields.values().stream().anyMatch(value -> !value.isEmpty())
                        || !chosenTags.isEmpty();
                addDraft = editor("add-" + editors, "add", null, chosenDeck.getName(), chosenType, chosenFields,
                        chosenTags, dirty);
                return addDraft;
            }
        };
    }

    private static void unknownFields(KelmaNoteType type, Map<String, String> fields, String at) {
        for (String name : fields.keySet()) {
            if (!type.getFields().contains(name)) {
                throw V1Error.invalidParams("The note type has no field named " + name + ".")
                        .with("pointer", "/" + at + "/" + name);
            }
        }
    }

    /** Changes the Add draft: replace sets the fields and tags given; append adds to them. */
    @SuppressWarnings("unchecked")
    private Supplier<Object> updateDraft(V1Params params) {
        String id = params.text("editorId");
        Map<String, Object> draft = addDraft;
        if (draft == null || !draft.get("id").equals(id)) {
            throw V1Error.notFound("No editor " + id + ": open the Add screen with editors.openAdd.");
        }
        String mode = params.has("mode") ? params.text("mode") : "replace";
        if (!mode.equals("replace") && !mode.equals("append")) {
            throw V1Params.missing("mode", "\"replace\" or \"append\"");
        }
        V1Params patch = V1Params.nested(params.raw("patch"), "patch", "deck", "noteType", "fields", "tags");
        KelmaNoteType type = patch.has("noteType")
                ? context.noteType(V1Params.reference(patch.raw("noteType"), "patch/noteType"))
                : context.noteType(new V1Params.Reference(Long.valueOf((String) ((Map<String, Object>)
                        draft.get("noteType")).get("id")), null));
        String deck = patch.has("deck") ? context.deck(V1Params.reference(patch.raw("deck"), "patch/deck")).getName()
                : (String) ((Map<String, Object>) draft.get("deck")).get("name");
        Map<String, String> given = patch.has("fields") ? V1Params.fieldValues(patch.raw("fields"), "patch/fields")
                : Map.of();
        unknownFields(type, given, "patch/fields");
        List<String> tags = patch.has("tags") ? V1NoteDrafts.strings(patch.raw("tags"), "patch/tags") : null;
        boolean append = mode.equals("append");
        return () -> {
            Map<String, String> fields = new LinkedHashMap<>((Map<String, String>) draft.get("fields"));
            fields.keySet().retainAll(type.getFields());
            given.forEach((name, value) -> fields.merge(name, value, (old, added) -> append ? old + added : added));
            List<String> oldTags = (List<String>) draft.get("tags");
            List<String> newTags = tags == null ? oldTags : append
                    ? new ArrayList<>(new LinkedHashSet<>(concat(oldTags, tags))) : tags;
            KelmaNewNote note = new KelmaNewNote(deck, type.getId(), append ? given : fields,
                    tags == null ? List.of() : append ? tags : newTags);
            if (!context.screens.fillAdd(note, append)) {
                throw V1Error.notFound("The Add screen isn't open any more.");
            }
            synchronized (this) {
                addDraft = editor(id, "add", null, deck, type, fields, newTags, true);
                return addDraft;
            }
        };
    }

    private static List<String> concat(List<String> first, List<String> second) {
        List<String> all = new ArrayList<>(first);
        all.addAll(second);
        return all;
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
