package tech.kelma.plugin;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A note to add: deck, note type, fields by name and tags. A Kotlin data class in Kelma Review; this compile-only
 * copy has its JVM shape.
 */
public final class KelmaNewNote {
    private final String deck;
    private final long noteTypeId;
    private final Map<String, String> fields;
    private final List<String> tags;

    public KelmaNewNote(String deck, long noteTypeId, Map<String, String> fields) {
        this(deck, noteTypeId, fields, List.of());
    }

    public KelmaNewNote(String deck, long noteTypeId, Map<String, String> fields, List<String> tags) {
        this.deck = deck;
        this.noteTypeId = noteTypeId;
        this.fields = fields;
        this.tags = tags;
    }

    public String getDeck() {
        return deck;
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

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaNewNote other && Objects.equals(deck, other.deck) && noteTypeId == other.noteTypeId
                && Objects.equals(fields, other.fields) && Objects.equals(tags, other.tags);
    }

    @Override
    public int hashCode() {
        return Objects.hash(deck, noteTypeId, fields, tags);
    }

    @Override
    public String toString() {
        return "KelmaNewNote(" + "deck=" + deck + ", " + "noteTypeId=" + noteTypeId + ", " +
                "fields=" + fields + ", " + "tags=" + tags + ")";
    }
}
