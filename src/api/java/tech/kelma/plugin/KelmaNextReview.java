package tech.kelma.plugin;

import java.util.Objects;

/**
 * What an answer would do now: when the card would be due, and the interval. A Kotlin data class in Kelma Review;
 * this compile-only copy has its JVM shape.
 */
public final class KelmaNextReview {
    private final int answer;
    private final long dueAtMillis;
    private final int intervalDays;

    public KelmaNextReview(int answer, long dueAtMillis, int intervalDays) {
        this.answer = answer;
        this.dueAtMillis = dueAtMillis;
        this.intervalDays = intervalDays;
    }

    public int getAnswer() {
        return answer;
    }

    public long getDueAtMillis() {
        return dueAtMillis;
    }

    public int getIntervalDays() {
        return intervalDays;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaNextReview other && answer == other.answer && dueAtMillis == other.dueAtMillis
                && intervalDays == other.intervalDays;
    }

    @Override
    public int hashCode() {
        return Objects.hash(answer, dueAtMillis, intervalDays);
    }

    @Override
    public String toString() {
        return "KelmaNextReview(" + "answer=" + answer + ", " + "dueAtMillis=" + dueAtMillis + ", " +
                "intervalDays=" + intervalDays + ")";
    }
}
