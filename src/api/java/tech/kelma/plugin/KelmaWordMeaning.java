package tech.kelma.plugin;

import java.util.Objects;

/**
 * A word's meaning, the learner's (you) or Kelma's.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWordMeaning {
    private final String lemma;
    private final String meaning;
    private final String source;

    public KelmaWordMeaning(
            String lemma,
            String meaning,
            String source) {
        this.lemma = lemma;
        this.meaning = meaning;
        this.source = source;
    }

    public String getLemma() {
        return lemma;
    }

    public String getMeaning() {
        return meaning;
    }

    public String getSource() {
        return source;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWordMeaning other
                && Objects.equals(lemma, other.lemma) && Objects.equals(meaning, other.meaning) && Objects.equals(source, other.source);
    }

    @Override
    public int hashCode() {
        return Objects.hash(lemma, meaning, source);
    }

    @Override
    public String toString() {
        return "KelmaWordMeaning(" + "lemma=" + lemma + ", " + "meaning=" + meaning + ", " + "source=" + source + ")";
    }
}
