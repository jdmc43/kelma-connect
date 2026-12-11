package tech.kelma.plugin;

/** A plugin's entrypoint: Kelma calls {@link #start} when the plugin loads and {@link #stop} before unloading it. */
public interface KelmaPlugin {
    void start(KelmaPluginContext context);

    default void stop() {
    }
}
