package tech.kelma.plugin;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A note: its fields by name, in the note type's order, and tags. A Kotlin data class in Kelma Review; this
 * compile-only copy has its JVM shape.
 */
public final class KelmaNote {
    private final String guid;
    private final long noteTypeId;
    private final Map<String, String> fields;
    private final List<String> tags;
    private final long modifiedAtMillis;
    private final List<Long> cardIds;

    public KelmaNote(
            String guid,
            long noteTypeId,
            Map<String, String> fields,
            List<String> tags,
            long modifiedAtMillis,
            List<Long> cardIds) {
        this.guid = guid;
        this.noteTypeId = noteTypeId;
        this.fields = fields;
        this.tags = tags;
        this.modifiedAtMillis = modifiedAtMillis;
        this.cardIds = cardIds;
    }

    public String getGuid() {
        return guid;
    }

    public long getNoteTypeId() {
        return noteTypeId;
    }

    public Map<String, String> getFields() {
        return fields;
    }

    public List<String> getTags() {
        return tags;
    }

    public long getModifiedAtMillis() {
        return modifiedAtMillis;
    }

    public List<Long> getCardIds() {
        return cardIds;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaNote other && Objects.equals(guid, other.guid) && noteTypeId == other.noteTypeId
                && Objects.equals(fields, other.fields) && Objects.equals(tags, other.tags)
                && modifiedAtMillis == other.modifiedAtMillis && Objects.equals(cardIds, other.cardIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(guid, noteTypeId, fields, tags, modifiedAtMillis, cardIds);
    }

    @Override
    public String toString() {
        return "KelmaNote(" + "guid=" + guid + ", " + "noteTypeId=" + noteTypeId + ", " + "fields=" + fields + ", " +
                "tags=" + tags + ", " + "modifiedAtMillis=" + modifiedAtMillis + ", " + "cardIds=" + cardIds + ")";
    }
}
