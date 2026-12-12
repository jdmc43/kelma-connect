package tech.kelma.plugin;

import java.util.List;
import java.util.Objects;

/**
 * What an import added.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaImported {
    private final int notes;
    private final int cards;
    private final int reviews;
    private final int media;
    private final List<String> warnings;

    public KelmaImported(
            int notes,
            int cards,
            int reviews,
            int media,
            List<String> warnings) {
        this.notes = notes;
        this.cards = cards;
        this.reviews = reviews;
        this.media = media;
        this.warnings = warnings;
    }

    public int getNotes() {
        return notes;
    }

    public int getCards() {
        return cards;
    }

    public int getReviews() {
        return reviews;
    }

    public int getMedia() {
        return media;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaImported other
                && notes == other.notes
                && cards == other.cards
                && reviews == other.reviews
                && media == other.media
                && Objects.equals(warnings, other.warnings);
    }

    @Override
    public int hashCode() {
        return Objects.hash(notes, cards, reviews, media, warnings);
    }

    @Override
    public String toString() {
        return "KelmaImported("
                + "notes=" + notes
                + ", cards=" + cards
                + ", reviews=" + reviews
                + ", media=" + media
                + ", warnings=" + warnings
                + ")";
    }
}
