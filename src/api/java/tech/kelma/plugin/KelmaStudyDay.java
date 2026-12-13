package tech.kelma.plugin;

import java.util.Objects;

/**
 * A study day: its ISO date, and when it began and the next begins (ms since 1970). A Kotlin data class in Kelma
 * Review 1.0.34 and later; this compile-only copy has its JVM shape.
 */
public final class KelmaStudyDay {
    private final String date;
    private final long startedAtMillis;
    private final long nextDayAtMillis;

    public KelmaStudyDay(String date, long startedAtMillis, long nextDayAtMillis) {
        this.date = date;
        this.startedAtMillis = startedAtMillis;
        this.nextDayAtMillis = nextDayAtMillis;
    }

    public String getDate() {
        return date;
    }

    public long getStartedAtMillis() {
        return startedAtMillis;
    }

    public long getNextDayAtMillis() {
        return nextDayAtMillis;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaStudyDay other && Objects.equals(date, other.date)
                && startedAtMillis == other.startedAtMillis && nextDayAtMillis == other.nextDayAtMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(date, startedAtMillis, nextDayAtMillis);
    }

    @Override
    public String toString() {
        return "KelmaStudyDay(date=" + date + ", startedAtMillis=" + startedAtMillis + ", nextDayAtMillis="
                + nextDayAtMillis + ")";
    }
}
