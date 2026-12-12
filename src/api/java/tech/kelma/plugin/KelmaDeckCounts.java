package tech.kelma.plugin;

import java.util.Objects;

/**
 * A deck's counts for today, as the deck list shows them.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaDeckCounts {
    private final String deck;
    private final int newCount;
    private final int learningCount;
    private final int reviewCount;
    private final int cardCount;

    public KelmaDeckCounts(
            String deck,
            int newCount,
            int learningCount,
            int reviewCount,
            int cardCount) {
        this.deck = deck;
        this.newCount = newCount;
        this.learningCount = learningCount;
        this.reviewCount = reviewCount;
        this.cardCount = cardCount;
    }

    public String getDeck() {
        return deck;
    }

    public int getNewCount() {
        return newCount;
    }

    public int getLearningCount() {
        return learningCount;
    }

    public int getReviewCount() {
        return reviewCount;
    }

    public int getCardCount() {
        return cardCount;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaDeckCounts other
                && Objects.equals(deck, other.deck)
                && newCount == other.newCount
                && learningCount == other.learningCount
                && reviewCount == other.reviewCount
                && cardCount == other.cardCount;
    }

    @Override
    public int hashCode() {
        return Objects.hash(deck, newCount, learningCount, reviewCount, cardCount);
    }

    @Override
    public String toString() {
        return "KelmaDeckCounts("
                + "deck=" + deck
                + ", newCount=" + newCount
                + ", learningCount=" + learningCount
                + ", reviewCount=" + reviewCount
                + ", cardCount=" + cardCount
                + ")";
    }
}
