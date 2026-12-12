package tech.kelma.plugin;

/** What a plugin may register. Each needs the matching capability in its manifest. */
public interface KelmaPluginContext {
    /** The plugin's manifest id. */
    String getPluginId();

    /** A command in Cmd/Ctrl+K and Plugin Manager (capability {@code Commands}). */
    void registerCommand(String id, String title, KelmaCommandHandler handler);

    /** Kelma's events, such as {@code app.started} and {@code review.completed} (capability {@code Events}). */
    void subscribe(String event, KelmaEventHandler handler);

    /** A card renderer the learner can assign to decks or note types (capability {@code Ui}). */
    void registerRenderer(String id, KelmaCardRenderer renderer);

    /** A diagnostic shown in Plugin Manager: level is debug, info, warn, or error. */
    void log(String level, String message);

    /** The learner's collection (capabilities {@code NotesRead} and {@code NotesWrite}). */
    KelmaCollection getCollection();

    /** Kelma's screens (capability {@code Screens}). */
    KelmaScreens getScreens();

    /** The accounts on this device, and syncing (capability {@code Accounts}). */
    KelmaAccounts getAccounts();

    /** The plugin's own small store. */
    KelmaSettings getSettings();

    /**
     * Asks the learner in a small dialog: one of the choices, or null when dismissed or unanswered (capability
     * {@code Screens}).
     */
    String ask(String title, String message, java.util.List<String> choices);
}
