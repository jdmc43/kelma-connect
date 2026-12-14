package tech.kelma.plugin;

import java.util.Objects;

/**
 * This note teaches this word.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWordLink {
    private final String lemma;
    private final String noteGuid;
    private final String how;
    private final long atMillis;

    public KelmaWordLink(
            String lemma,
            String noteGuid,
            String how,
            long atMillis) {
        this.lemma = lemma;
        this.noteGuid = noteGuid;
        this.how = how;
        this.atMillis = atMillis;
    }

    public String getLemma() {
        return lemma;
    }

    public String getNoteGuid() {
        return noteGuid;
    }

    public String getHow() {
        return how;
    }

    public long getAtMillis() {
        return atMillis;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWordLink other
                && Objects.equals(lemma, other.lemma) && Objects.equals(noteGuid, other.noteGuid) && Objects.equals(how, other.how) && atMillis == other.atMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(lemma, noteGuid, how, atMillis);
    }

    @Override
    public String toString() {
        return "KelmaWordLink(" + "lemma=" + lemma + ", " + "noteGuid=" + noteGuid + ", " + "how=" + how + ", " + "atMillis=" + atMillis + ")";
    }
}
