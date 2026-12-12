package tech.kelma.connect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
        asked.add("select " + cardId);
        return "browse".equals(screen);
    }

    @Override
    public boolean fillAdd(KelmaNewNote note, boolean append) {
        if (!"add".equals(screen)) {
            return false;
        }
        asked.add((append ? "append " : "fill ") + note.getFields());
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
