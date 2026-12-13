package tech.kelma.connect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaReviewerState;
import tech.kelma.plugin.KelmaScreens;

/** Kelma's screens for tests: what shows, and what KelmaConnect asked of them. */
final class FakeScreens implements KelmaScreens {
    final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    final List<String> browsed = new ArrayList<>();
    final List<KelmaNewNote> addScreens = new ArrayList<>();
    String screen = "decks";
    Long selection;
    KelmaReviewerState reviewer;

    @Override
    public void browse(String query) {
        browsed.add(query);
        screen = "browse";
    }

    @Override
    public void add(KelmaNewNote note) {
        addScreens.add(note);
        screen = "add";
        draft = note;
    }

    @Override
    public String current() {
        return screen;
    }

    @Override
    public Long browseSelection() {
        return "browse".equals(screen) ? selection : null;
    }

    @Override
    public boolean selectInBrowse(long cardId) {
        return selectInBrowse(List.of(cardId));
    }

    final List<Long> selected = new ArrayList<>();

    @Override
    public List<Long> browseSelectedCards() {
        return "browse".equals(screen) ? List.copyOf(selected) : List.of();
    }

    @Override
    public boolean selectInBrowse(List<Long> cardIds) {
        asked.add("select " + cardIds);
        if (!"browse".equals(screen)) {
            return false;
        }
        selected.clear();
        selected.addAll(cardIds);
        selection = cardIds.isEmpty() ? null : cardIds.get(0);
        return true;
    }

    @Override
    public boolean sortBrowse(String column, boolean ascending) {
        asked.add("sort " + column + (ascending ? " ascending" : " descending"));
        return "browse".equals(screen);
    }

    /** The Add screen's note as it stands, while it shows. */
    KelmaNewNote draft;

    @Override
    public KelmaNewNote addDraft() {
        return "add".equals(screen) ? draft : null;
    }

    @Override
    public boolean fillAdd(KelmaNewNote note, boolean append) {
        if (!"add".equals(screen)) {
            return false;
        }
        asked.add((append ? "append " : "fill ") + note.getFields());
        Map<String, String> fields = new LinkedHashMap<>(draft == null ? Map.of() : draft.getFields());
        note.getFields().forEach((name, value) ->
                fields.merge(name, value, (old, added) -> append ? old + added : added));
        List<String> tags = new ArrayList<>(draft == null ? List.of() : draft.getTags());
        if (!append) {
            tags = note.getTags().isEmpty() ? tags : new ArrayList<>(note.getTags());
        } else {
            for (String tag : note.getTags()) {
                if (!tags.contains(tag)) {
                    tags.add(tag);
                }
            }
        }
        draft = new KelmaNewNote(note.getDeck(), note.getNoteTypeId(), fields, tags);
        return true;
    }

    @Override
    public void editNote(String guid) {
        asked.add("edit " + guid);
    }

    @Override
    public void deckList() {
        asked.add("deck list");
    }

    @Override
    public boolean deckOverview(String deck) {
        asked.add("overview " + deck);
        return deck.equals("Japanese");
    }

    @Override
    public boolean study(String deck) {
        asked.add("study " + deck);
        return deck.equals("Japanese");
    }

    @Override
    public KelmaReviewerState reviewer() {
        return reviewer;
    }

    private boolean inReviewer(String what) {
        if (reviewer == null || reviewer.getCardId() == null) {
            return false;
        }
        asked.add(what);
        return true;
    }

    @Override
    public boolean showQuestion() {
        return inReviewer("question");
    }

    @Override
    public boolean showAnswer() {
        return inReviewer("answer");
    }

    @Override
    public boolean answer(int answer) {
        return reviewer != null && reviewer.getAnswerShown() && inReviewer("answered " + answer);
    }

    @Override
    public boolean restartTimer() {
        return inReviewer("timer");
    }

    @Override
    public boolean replayAudio() {
        return inReviewer("audio");
    }

    @Override
    public boolean undo() {
        return reviewer != null && reviewer.getCanUndo() && inReviewer("undo");
    }

    @Override
    public void importFile(String path) {
        asked.add("import " + path);
    }

    @Override
    public void quit() {
        asked.add("quit");
    }
}
