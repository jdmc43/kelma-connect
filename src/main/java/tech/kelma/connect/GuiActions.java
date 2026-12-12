package tech.kelma.connect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaReviewerState;
import tech.kelma.plugin.KelmaScreens;
import tech.kelma.plugin.KelmaTemplate;

/**
 * Anki-Connect's graphical actions, carried out by Kelma's own screens: Browse, the Add screen, the deck list and
 * overview, the reviewer's controls, the import dialog and quitting. Anki's Card Browser is Kelma's Browse, and its
 * "edit" dialog is Browse with the note's card selected.
 */
final class GuiActions {
    /** How long quitting waits, so the reply to {@code guiExitAnki} goes out first. */
    private static final long QUIT_DELAY_MILLIS = 250;

    private final Lookups lookups;
    private final KelmaScreens screens;

    GuiActions(Lookups lookups, KelmaScreens screens) {
        this.lookups = lookups;
        this.screens = screens;
    }

    void registerInto(LegacyApi api) {
        api.register("guiBrowse", (params, call) -> Lookups.kelma(() -> {
            String query = params.optionalText("query");
            screens.browse(Lookups.query(query));
            return lookups.foundCards(query);
        }));
        api.register("guiSelectCard", (params, call) -> Lookups.kelma(() -> select(params.raw("card"), "card")));
        api.register("guiSelectNote", (params, call) -> Lookups.kelma(() -> select(params.raw("note"), "note")));
        api.register("guiSelectedNotes", (params, call) -> Lookups.kelma(this::selectedNotes));
        api.register("guiAddCards", (params, call) -> Lookups.kelma(() -> {
            screens.add(draft(params.raw("note")));
            return 0;
        }));
        api.register("guiAddNoteSetData", (params, call) -> Lookups.kelma(() -> {
            if (!screens.fillAdd(draft(params.raw("note")), params.bool("append", false))) {
                throw new ActionError("Add Note dialog is not open");
            }
            return true;
        }));
        api.register("guiEditNote", (params, call) -> Lookups.kelma(() -> {
            String guid = lookups.guids(List.of(Params.integer(params.raw("note"), "note"))).get(0);
            if (guid == null) {
                throw new ActionError("Note was not found: " + params.raw("note"));
            }
            screens.editNote(guid);
            return null;
        }));
        api.register("guiCurrentCard", (params, call) -> Lookups.kelma(this::currentCard));
        api.register("guiStartCardTimer", (params, call) -> Lookups.kelma(screens::restartTimer));
        api.register("guiShowQuestion", (params, call) -> Lookups.kelma(screens::showQuestion));
        api.register("guiShowAnswer", (params, call) -> Lookups.kelma(screens::showAnswer));
        api.register("guiAnswerCard", (params, call) -> Lookups.kelma(() -> {
            long ease = Params.integer(params.raw("ease"), "ease");
            return ease >= 1 && ease <= 4 && screens.answer((int) ease);
        }));
        api.register("guiUndo", (params, call) -> Lookups.kelma(screens::undo));
        api.register("guiPlayAudio", (params, call) -> Lookups.kelma(screens::replayAudio));
        api.register("guiReviewActive", (params, call) -> Lookups.kelma(() -> screens.reviewer() != null));
        api.register("guiDeckBrowser", (params, call) -> Lookups.kelma(() -> {
            screens.deckList();
            return null;
        }));
        api.register("guiDeckOverview", (params, call) -> Lookups.kelma(() ->
                screens.deckOverview(params.text("name"))));
        api.register("guiDeckReview", (params, call) -> Lookups.kelma(() -> screens.study(params.text("name"))));
        api.register("guiImportFile", (params, call) -> Lookups.kelma(() -> {
            screens.importFile(params.optionalText("path"));
            return null;
        }));
        api.register("guiExitAnki", (params, call) -> Lookups.kelma(() -> {
            Thread quitting = new Thread(() -> {
                try {
                    Thread.sleep(QUIT_DELAY_MILLIS);
                    screens.quit();
                } catch (InterruptedException | KelmaPluginException ignored) {
                    // Kelma is closing already, or can't be quit from here.
                }
            }, "KelmaConnect quit");
            quitting.setDaemon(true);
            quitting.start();
            return null;
        }));
    }

    /** Selects a card in Browse; one Browse doesn't list clears the selection. False when Browse isn't showing. */
    private boolean select(Object number, String name) {
        long card = lookups.cardIds(List.of(Params.integer(number, name))).get(0);
        return screens.selectInBrowse(card);
    }

    private List<Long> selectedNotes() {
        Long selected = screens.browseSelection();
        if (selected == null) {
            return List.of();
        }
        return lookups.collection.cards(List.of(selected)).stream()
                .map(card -> lookups.noteNumber(card.getNoteGuid())).toList();
    }

    /** A note for the Add screen, as {@code addNote} takes one; its audio, video and pictures are stored first. */
    private KelmaNewNote draft(Object input) {
        Map<?, ?> note = NoteInput.of(input);
        KelmaNoteType type = NoteInput.noteType(lookups.collection, note);
        String deck = note.get("deckName") instanceof String name ? name : "";
        Map<String, String> fields = NoteInput.fields(note.get("fields"), type.getFields(), new ArrayList<>());
        Attachments.store(lookups.collection, note, type.getFields(), fields);
        return new KelmaNewNote(deck, type.getId(), fields, NoteInput.tags(note.get("tags")));
    }

    /** The card the reviewer shows, as {@code cardsInfo} has it, with its template's name and the answer buttons. */
    private Object currentCard() {
        KelmaReviewerState reviewer = screens.reviewer();
        if (reviewer == null || reviewer.getCardId() == null) {
            return null;
        }
        long number = lookups.cardNumbers(List.of(reviewer.getCardId())).get(0);
        Map<String, Object> record = CardRecords.info(lookups, List.of(number), null).get(0);
        if (record.isEmpty()) {
            return null;
        }
        KelmaCardInfo card = lookups.cardsByNumber(List.of(number)).get(number);
        List<KelmaTemplate> templates = lookups.modelById(lookups.notesByGuid(List.of(card.getNoteGuid()))
                .get(card.getNoteGuid()).getNoteTypeId()).getTemplates();
        record.put("template", templates.get(Math.min(card.getTemplate(), templates.size() - 1)).getName());
        record.put("buttons", List.of(1, 2, 3, 4));
        return record;
    }
}
