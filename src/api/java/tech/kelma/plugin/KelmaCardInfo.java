package tech.kelma.plugin;

import java.util.Objects;

/**
 * A card and where it stands; a new card has no due time, interval or memory. A Kotlin data class in Kelma Review;
 * this compile-only copy has its JVM shape.
 */
public final class KelmaCardInfo {
    private final long id;
    private final String noteGuid;
    private final String deck;
    private final int template;
    private final String phase;
    private final boolean suspended;
    private final boolean buried;
    private final int flag;
    private final Long dueAtMillis;
    private final int intervalDays;
    private final Double stability;
    private final Double difficulty;
    private final int reviews;
    private final int lapses;
    private final long modifiedAtMillis;

    public KelmaCardInfo(
            long id,
            String noteGuid,
            String deck,
            int template,
            String phase,
            boolean suspended,
            boolean buried,
            int flag,
            Long dueAtMillis,
            int intervalDays,
            Double stability,
            Double difficulty,
            int reviews,
            int lapses,
            long modifiedAtMillis) {
        this.id = id;
        this.noteGuid = noteGuid;
        this.deck = deck;
        this.template = template;
        this.phase = phase;
        this.suspended = suspended;
        this.buried = buried;
        this.flag = flag;
        this.dueAtMillis = dueAtMillis;
        this.intervalDays = intervalDays;
        this.stability = stability;
        this.difficulty = difficulty;
        this.reviews = reviews;
        this.lapses = lapses;
        this.modifiedAtMillis = modifiedAtMillis;
    }

    public long getId() {
        return id;
    }

    public String getNoteGuid() {
        return noteGuid;
    }

    public String getDeck() {
        return deck;
    }

    public int getTemplate() {
        return template;
    }

    public String getPhase() {
        return phase;
    }

    public boolean getSuspended() {
        return suspended;
    }

    public boolean getBuried() {
        return buried;
    }

    public int getFlag() {
        return flag;
    }

    public Long getDueAtMillis() {
        return dueAtMillis;
    }

    public int getIntervalDays() {
        return intervalDays;
    }

    public Double getStability() {
        return stability;
    }

    public Double getDifficulty() {
        return difficulty;
    }

    public int getReviews() {
        return reviews;
    }

    public int getLapses() {
        return lapses;
    }

    public long getModifiedAtMillis() {
        return modifiedAtMillis;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaCardInfo other && id == other.id && Objects.equals(noteGuid, other.noteGuid)
                && Objects.equals(deck, other.deck) && template == other.template
                && Objects.equals(phase, other.phase) && suspended == other.suspended && buried == other.buried
                && flag == other.flag && Objects.equals(dueAtMillis, other.dueAtMillis)
                && intervalDays == other.intervalDays && Objects.equals(stability, other.stability)
                && Objects.equals(difficulty, other.difficulty) && reviews == other.reviews && lapses == other.lapses
                && modifiedAtMillis == other.modifiedAtMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                id, noteGuid, deck, template, phase, suspended, buried, flag, dueAtMillis, intervalDays, stability,
                difficulty, reviews, lapses, modifiedAtMillis);
    }

    @Override
    public String toString() {
        return "KelmaCardInfo(" + "id=" + id + ", " + "noteGuid=" + noteGuid + ", " + "deck=" + deck + ", " +
                "template=" + template + ", " + "phase=" + phase + ", " + "suspended=" + suspended + ", " +
                "buried=" + buried + ", " + "flag=" + flag + ", " + "dueAtMillis=" + dueAtMillis + ", " +
                "intervalDays=" + intervalDays + ", " + "stability=" + stability + ", " +
                "difficulty=" + difficulty + ", " + "reviews=" + reviews + ", " + "lapses=" + lapses + ", " +
                "modifiedAtMillis=" + modifiedAtMillis + ")";
    }
}
