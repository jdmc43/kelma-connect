package tech.kelma.plugin;

import java.util.List;
import java.util.Objects;

/**
 * An added note and the cards it made. A Kotlin data class in Kelma Review; this compile-only copy has its JVM
 * shape.
 */
public final class KelmaAddedNote {
    private final String guid;
    private final List<Long> cardIds;

    public KelmaAddedNote(String guid, List<Long> cardIds) {
        this.guid = guid;
        this.cardIds = cardIds;
    }

    public String getGuid() {
        return guid;
    }

    public List<Long> getCardIds() {
        return cardIds;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaAddedNote other && Objects.equals(guid, other.guid)
                && Objects.equals(cardIds, other.cardIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(guid, cardIds);
    }

    @Override
    public String toString() {
        return "KelmaAddedNote(" + "guid=" + guid + ", " + "cardIds=" + cardIds + ")";
    }
}
