package tech.kelma.plugin;

import java.util.Objects;

/**
 * One answer from a card's history. A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaReview {
    private final long id;
    private final long cardId;
    private final int answer;
    private final long takenMillis;
    private final int intervalDays;
    private final int previousIntervalDays;
    private final String kind;

    public KelmaReview(
            long id,
            long cardId,
            int answer,
            long takenMillis,
            int intervalDays,
            int previousIntervalDays,
            String kind) {
        this.id = id;
        this.cardId = cardId;
        this.answer = answer;
        this.takenMillis = takenMillis;
        this.intervalDays = intervalDays;
        this.previousIntervalDays = previousIntervalDays;
        this.kind = kind;
    }

    public long getId() {
        return id;
    }

    public long getCardId() {
        return cardId;
    }

    public int getAnswer() {
        return answer;
    }

    public long getTakenMillis() {
        return takenMillis;
    }

    public int getIntervalDays() {
        return intervalDays;
    }

    public int getPreviousIntervalDays() {
        return previousIntervalDays;
    }

    public String getKind() {
        return kind;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaReview other && id == other.id && cardId == other.cardId && answer == other.answer
                && takenMillis == other.takenMillis && intervalDays == other.intervalDays
                && previousIntervalDays == other.previousIntervalDays && Objects.equals(kind, other.kind);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, cardId, answer, takenMillis, intervalDays, previousIntervalDays, kind);
    }

    @Override
    public String toString() {
        return "KelmaReview(" + "id=" + id + ", " + "cardId=" + cardId + ", " + "answer=" + answer + ", " +
                "takenMillis=" + takenMillis + ", " + "intervalDays=" + intervalDays + ", " +
                "previousIntervalDays=" + previousIntervalDays + ", " + "kind=" + kind + ")";
    }
}
