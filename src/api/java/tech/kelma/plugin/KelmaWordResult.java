package tech.kelma.plugin;

import java.util.Objects;

/**
 * Whether an operation was recorded, else why not.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWordResult {
    private final String id;
    private final boolean recorded;
    private final String error;

    public KelmaWordResult(
            String id,
            boolean recorded,
            String error) {
        this.id = id;
        this.recorded = recorded;
        this.error = error;
    }

    public String getId() {
        return id;
    }

    public boolean getRecorded() {
        return recorded;
    }

    public String getError() {
        return error;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWordResult other
                && Objects.equals(id, other.id) && recorded == other.recorded && Objects.equals(error, other.error);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, recorded, error);
    }

    @Override
    public String toString() {
        return "KelmaWordResult(" + "id=" + id + ", " + "recorded=" + recorded + ", " + "error=" + error + ")";
    }
}
