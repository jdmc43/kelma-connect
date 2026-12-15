package tech.kelma.plugin;

import java.util.Objects;

/**
 * A word the lexicon doesn't have, the learner's own.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaUserLemma {
    private final String lemma;
    private final String headword;
    private final String pos;
    private final java.util.List<String> forms;

    public KelmaUserLemma(
            String lemma,
            String headword,
            String pos,
            java.util.List<String> forms) {
        this.lemma = lemma;
        this.headword = headword;
        this.pos = pos;
        this.forms = forms;
    }

    public String getLemma() {
        return lemma;
    }

    public String getHeadword() {
        return headword;
    }

    public String getPos() {
        return pos;
    }

    public java.util.List<String> getForms() {
        return forms;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaUserLemma other
                && Objects.equals(lemma, other.lemma) && Objects.equals(headword, other.headword) && Objects.equals(pos, other.pos) && Objects.equals(forms, other.forms);
    }

    @Override
    public int hashCode() {
        return Objects.hash(lemma, headword, pos, forms);
    }

    @Override
    public String toString() {
        return "KelmaUserLemma(" + "lemma=" + lemma + ", " + "headword=" + headword + ", " + "pos=" + pos + ", " + "forms=" + forms + ")";
    }
}
