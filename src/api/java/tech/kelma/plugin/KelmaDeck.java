package tech.kelma.plugin;

import java.util.Objects;

/**
 * A deck, by its full name, and the id of the preset it uses (null: its own options).
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaDeck {
    private final String name;
    private final String presetId;

    public KelmaDeck(String name) {
        this(name, null);
    }

    public KelmaDeck(
            String name,
            String presetId) {
        this.name = name;
        this.presetId = presetId;
    }

    public String getName() {
        return name;
    }

    public String getPresetId() {
        return presetId;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaDeck other
                && Objects.equals(name, other.name)
                && Objects.equals(presetId, other.presetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, presetId);
    }

    @Override
    public String toString() {
        return "KelmaDeck("
                + "name=" + name
                + ", presetId=" + presetId
                + ")";
    }
}
