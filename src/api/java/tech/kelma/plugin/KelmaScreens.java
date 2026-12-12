package tech.kelma.plugin;

/** Kelma's screens (capability {@code Screens}). */
public interface KelmaScreens {
    void browse(String query);

    void add(KelmaNewNote note);

    String current();

    Long browseSelection();

    boolean selectInBrowse(long cardId);

    boolean fillAdd(KelmaNewNote note, boolean append);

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
