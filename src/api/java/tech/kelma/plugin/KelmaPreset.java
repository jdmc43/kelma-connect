package tech.kelma.plugin;

import java.util.List;
import java.util.Objects;

/**
 * A deck options preset: the decks that use it share its options.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaPreset {
    private final String id;
    private final String name;
    private final KelmaDeckOptions options;
    private final List<String> decks;

    public KelmaPreset(
            String id,
            String name,
            KelmaDeckOptions options,
            List<String> decks) {
        this.id = id;
        this.name = name;
        this.options = options;
        this.decks = decks;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public KelmaDeckOptions getOptions() {
        return options;
    }

    public List<String> getDecks() {
        return decks;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaPreset other
                && Objects.equals(id, other.id)
                && Objects.equals(name, other.name)
                && Objects.equals(options, other.options)
                && Objects.equals(decks, other.decks);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, options, decks);
    }

    @Override
    public String toString() {
        return "KelmaPreset("
                + "id=" + id
                + ", name=" + name
                + ", options=" + options
                + ", decks=" + decks
                + ")";
    }
}
