package tech.kelma.plugin;

import java.util.Objects;

/**
 * A deck, by its full name. A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaDeck {
    private final String name;

    public KelmaDeck(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaDeck other && Objects.equals(name, other.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name);
    }

    @Override
    public String toString() {
        return "KelmaDeck(" + "name=" + name + ")";
    }
}
