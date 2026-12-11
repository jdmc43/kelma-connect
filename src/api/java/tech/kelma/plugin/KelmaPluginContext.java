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
}
