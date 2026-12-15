package tech.kelma.plugin;

import java.util.Objects;

/**
 * A card of a linked note, as this device schedules it.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWordCard {
    private final String noteGuid;
    private final long cardId;
    private final int template;
    private final String phase;
    private final long scheduledDays;
    private final boolean suspended;
    private final long lastReviewMillis;

    public KelmaWordCard(
            String noteGuid,
            long cardId,
            int template,
            String phase,
            long scheduledDays,
            boolean suspended,
            long lastReviewMillis) {
        this.noteGuid = noteGuid;
        this.cardId = cardId;
        this.template = template;
        this.phase = phase;
        this.scheduledDays = scheduledDays;
        this.suspended = suspended;
        this.lastReviewMillis = lastReviewMillis;
    }

    public String getNoteGuid() {
        return noteGuid;
    }

    public long getCardId() {
        return cardId;
    }

    public int getTemplate() {
        return template;
    }

    public String getPhase() {
        return phase;
    }

    public long getScheduledDays() {
        return scheduledDays;
    }

    public boolean getSuspended() {
        return suspended;
    }

    public long getLastReviewMillis() {
        return lastReviewMillis;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWordCard other
                && Objects.equals(noteGuid, other.noteGuid) && cardId == other.cardId && template == other.template && Objects.equals(phase, other.phase) && scheduledDays == other.scheduledDays && suspended == other.suspended && lastReviewMillis == other.lastReviewMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(noteGuid, cardId, template, phase, scheduledDays, suspended, lastReviewMillis);
    }

    @Override
    public String toString() {
        return "KelmaWordCard(" + "noteGuid=" + noteGuid + ", " + "cardId=" + cardId + ", " + "template=" + template + ", " + "phase=" + phase + ", " + "scheduledDays=" + scheduledDays + ", " + "suspended=" + suspended + ", " + "lastReviewMillis=" + lastReviewMillis + ")";
    }
}
