package tech.kelma.plugin;

import java.util.Objects;

/**
 * The learner said so: a stage or ignored, at a time.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWordMark {
    private final String lemma;
    private final String state;
    private final long atMillis;

    public KelmaWordMark(
            String lemma,
            String state,
            long atMillis) {
        this.lemma = lemma;
        this.state = state;
        this.atMillis = atMillis;
    }

    public String getLemma() {
        return lemma;
    }

    public String getState() {
        return state;
    }

    public long getAtMillis() {
        return atMillis;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWordMark other
                && Objects.equals(lemma, other.lemma) && Objects.equals(state, other.state) && atMillis == other.atMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(lemma, state, atMillis);
    }

    @Override
    public String toString() {
        return "KelmaWordMark(" + "lemma=" + lemma + ", " + "state=" + state + ", " + "atMillis=" + atMillis + ")";
    }
}
