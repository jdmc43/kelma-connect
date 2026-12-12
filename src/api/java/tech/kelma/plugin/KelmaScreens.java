package tech.kelma.plugin;

/** Kelma's screens (capability {@code Screens}). */
public interface KelmaScreens {
    void browse(String query);

    void add(KelmaNewNote note);
}
