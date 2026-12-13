package tech.kelma.plugin;

import java.util.List;

/** Kelma's screens (capability {@code Screens}). */
public interface KelmaScreens {
    void browse(String query);

    void add(KelmaNewNote note);

    String current();

    Long browseSelection();

    boolean selectInBrowse(long cardId);

    /** Kelma Review 1.0.34 and later. */
    List<Long> browseSelectedCards();

    /** Kelma Review 1.0.34 and later. */
    boolean selectInBrowse(List<Long> cardIds);

    /** Kelma Review 1.0.34 and later. */
    boolean sortBrowse(String column, boolean ascending);

    boolean fillAdd(KelmaNewNote note, boolean append);

    /** Kelma Review 1.0.34 and later. */
    KelmaNewNote addDraft();

    void editNote(String guid);

    void deckList();

    boolean deckOverview(String deck);

    boolean study(String deck);

    KelmaReviewerState reviewer();

    boolean showQuestion();

    boolean showAnswer();

    boolean answer(int answer);

    boolean restartTimer();

    boolean replayAudio();

    boolean undo();

    void importFile(String path);

    void quit();
}
