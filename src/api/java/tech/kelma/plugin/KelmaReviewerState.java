package tech.kelma.plugin;

import java.util.Objects;

/**
 * The reviewer: its deck, the card it shows (null while it waits or when done), and whether the answer shows.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaReviewerState {
    private final String deck;
    private final Long cardId;
    private final boolean answerShown;
    private final boolean canUndo;

    public KelmaReviewerState(
            String deck,
            Long cardId,
            boolean answerShown,
            boolean canUndo) {
        this.deck = deck;
        this.cardId = cardId;
        this.answerShown = answerShown;
        this.canUndo = canUndo;
    }

    public String getDeck() {
        return deck;
    }

    public Long getCardId() {
        return cardId;
    }

    public boolean getAnswerShown() {
        return answerShown;
    }

    public boolean getCanUndo() {
        return canUndo;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaReviewerState other
                && Objects.equals(deck, other.deck)
                && Objects.equals(cardId, other.cardId)
                && answerShown == other.answerShown
                && canUndo == other.canUndo;
    }

    @Override
    public int hashCode() {
        return Objects.hash(deck, cardId, answerShown, canUndo);
    }

    @Override
    public String toString() {
        return "KelmaReviewerState("
                + "deck=" + deck
                + ", cardId=" + cardId
                + ", answerShown=" + answerShown
                + ", canUndo=" + canUndo
                + ")";
    }
}
