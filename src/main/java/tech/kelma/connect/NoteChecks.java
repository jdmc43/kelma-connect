package tech.kelma.connect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaAddedNote;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaNoteType;

/**
 * A note to add, checked as Anki-Connect checks one, in its words: its note type and deck must exist, its first
 * field must not be empty, and it mustn't repeat another note's first field unless duplicates are allowed. Checking
 * neither adds the note nor fetches its media.
 */
final class NoteChecks {
    private NoteChecks() {
    }

    /** A note that passed: its note type, deck, fields (without media yet), tags, and the request's note. */
    record Ready(KelmaNoteType type, String deck, Map<String, String> fields, List<String> tags, Map<?, ?> note) {
        String first() {
            return type.getFields().isEmpty() ? "" : fields.getOrDefault(type.getFields().get(0), "");
        }

        boolean allowsDuplicates() {
            Map<?, ?> options = note.get("options") instanceof Map<?, ?> map ? map : Map.of();
            return Params.bool(options.get("allowDuplicate"), "allowDuplicate", false);
        }
    }

    static Ready check(Lookups lookups, Object input) {
        Map<?, ?> note = NoteInput.of(input);
        KelmaNoteType type = NoteInput.noteType(lookups.collection, note);
        if (!(note.get("deckName") instanceof String deck) || deck.isBlank()) {
            throw new ActionError("Deck name is required");
        }
        if (lookups.collection.decks().stream().noneMatch(each -> each.getName().equalsIgnoreCase(deck))) {
            throw new ActionError("deck was not found: " + deck);
        }
        List<String> unknown = new ArrayList<>();
        Map<String, String> fields = NoteInput.fields(note.get("fields"), type.getFields(), unknown);
        String firstName = type.getFields().isEmpty() ? null : type.getFields().get(0);
        String first = firstName == null ? "" : fields.getOrDefault(firstName, "");
        if (NoteInput.plain(first).isEmpty() && !Attachments.target(note, type.getFields(), firstName)) {
            throw new ActionError(Attachments.emptyMessage(type, unknown));
        }
        Map<?, ?> options = note.get("options") instanceof Map<?, ?> map ? map : Map.of();
        if (NoteInput.duplicate(lookups.collection, type, deck, first, options)) {
            throw new ActionError("cannot create note because it is a duplicate");
        }
        return new Ready(type, deck, fields, NoteInput.tags(note.get("tags")), note);
    }

    /** Stores the note's media, then adds it; its number. */
    static long add(Lookups lookups, Ready ready) {
        Attachments.store(lookups.collection, ready.note(), ready.type().getFields(), ready.fields());
        KelmaAddedNote added = lookups.collection.addNotes(
                List.of(new KelmaNewNote(ready.deck(), ready.type().getId(), ready.fields(), ready.tags()))).get(0);
        return lookups.noteNumber(added.getGuid());
    }

    /** Each note's error, or null when it can be added; a note repeating an earlier one in the list is a duplicate. */
    static List<String> errors(Lookups lookups, List<Object> notes) {
        List<String> errors = new ArrayList<>();
        List<Ready> earlier = new ArrayList<>();
        for (Object note : notes) {
            try {
                Ready ready = check(lookups, note);
                boolean repeats = !ready.allowsDuplicates() && earlier.stream().anyMatch(other ->
                        other.type().getId() == ready.type().getId()
                                && NoteInput.plain(other.first()).equals(NoteInput.plain(ready.first())));
                errors.add(repeats ? "cannot create note because it is a duplicate" : null);
                earlier.add(ready);
            } catch (ActionError refused) {
                errors.add(refused.getMessage());
            }
        }
        return errors;
    }

    /** A list of errors as Anki-Connect writes one in a message: Python's {@code ['...', None]}. */
    static String pythonList(List<String> errors) {
        List<String> items = new ArrayList<>();
        for (String error : errors) {
            items.add(error == null ? "None" : "'" + error.replace("\\", "\\\\").replace("'", "\\'") + "'");
        }
        return "[" + String.join(", ", items) + "]";
    }
}
