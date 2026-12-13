package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;

/**
 * A note in an Anki-Connect request ({@code deckName}, {@code modelName}, {@code fields}, {@code tags},
 * {@code options}, and {@code audio}, {@code video}, {@code picture}), read by the legacy API's input rules.
 */
final class NoteInput {
    private NoteInput() {
    }

    /** The note object of a request; a missing one is refused as Anki-Connect does. */
    static Map<?, ?> of(Object note) {
        if (!(note instanceof Map<?, ?> map)) {
            throw new ActionError("note must be an object");
        }
        return map;
    }

    /** The note type named by {@code modelName}. */
    static KelmaNoteType noteType(KelmaCollection collection, Map<?, ?> note) {
        if (!(note.get("modelName") instanceof String name) || name.isBlank()) {
            throw new ActionError("Model name is required");
        }
        return noteType(collection, name);
    }

    static KelmaNoteType noteType(KelmaCollection collection, String name) {
        List<KelmaNoteType> types = collection.noteTypes();
        return types.stream().filter(type -> type.getName().equals(name)).findFirst()
                .or(() -> types.stream().filter(type -> type.getName().equalsIgnoreCase(name)).findFirst())
                .orElseThrow(() -> new ActionError("model was not found: " + name));
    }

    /**
     * The fields given, keyed by the note type's names: an exact name wins, otherwise a name that matches ignoring case
     * and surrounding spaces; two keys for one field fail. Null is empty; numbers and booleans become their text.
     * Names that match no field are put in [unknown].
     */
    static Map<String, String> fields(Object given, List<String> names, List<String> unknown) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (given == null) {
            return fields;
        }
        if (!(given instanceof Map<?, ?> map)) {
            throw new ActionError("fields must be an object");
        }
        Map<String, Boolean> exact = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            String name = fieldName(key, names);
            if (name == null) {
                unknown.add(key);
                continue;
            }
            boolean isExact = name.equals(key);
            if (fields.containsKey(name)) {
                if (exact.get(name) == isExact) {
                    throw new ActionError("Conflicting field names for " + name);
                }
                if (!isExact) {
                    continue;
                }
            }
            fields.put(name, fieldValue(key, entry.getValue()));
            exact.put(name, isExact);
        }
        return fields;
    }

    /** The note type's field a key names (case and surrounding spaces aside), or null. */
    static String fieldName(String key, List<String> names) {
        if (names.contains(key)) {
            return key;
        }
        String wanted = key.trim().toLowerCase(Locale.ROOT);
        return names.stream().filter(name -> name.trim().toLowerCase(Locale.ROOT).equals(wanted))
                .findFirst().orElse(null);
    }

    private static String fieldValue(String key, Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Map<?, ?> || value instanceof List<?>) {
            throw new ActionError("Field values must be strings: " + key);
        }
        return value instanceof String string ? string : Json.write(value);
    }

    /** Tags as a list, or as one string of space-separated tags. */
    static List<String> tags(Object given) {
        List<String> tags = new ArrayList<>();
        if (given instanceof String string) {
            for (String tag : string.trim().split("\\s+")) {
                if (!tag.isEmpty()) {
                    tags.add(tag);
                }
            }
        } else if (given instanceof List<?> list) {
            for (Object tag : list) {
                if (tag != null && !String.valueOf(tag).isBlank()) {
                    tags.add(String.valueOf(tag).trim());
                }
            }
        } else if (given != null) {
            throw new ActionError("tags must be a list or a string");
        }
        return tags;
    }

    /** Whether the note's first field repeats another note's, as Anki-Connect's duplicate check decides. */
    static boolean duplicate(KelmaCollection collection, KelmaNoteType type, String deck, String first,
            Map<?, ?> options) {
        if (Params.bool(options.get("allowDuplicate"), "allowDuplicate", false)) {
            return false;
        }
        Map<?, ?> scope = options.get("duplicateScopeOptions") instanceof Map<?, ?> map ? map : Map.of();
        boolean inDeck = "deck".equals(options.get("duplicateScope"));
        String scopeDeck = scope.get("deckName") instanceof String name ? name : deck;
        boolean children = Params.bool(scope.get("checkChildren"), "checkChildren", false);
        boolean allModels = Params.bool(scope.get("checkAllModels"), "checkAllModels", false);
        return !duplicates(collection, allModels ? collection.noteTypes() : List.of(type), first,
                inDeck ? scopeDeck : null, children).isEmpty();
    }

    /**
     * The notes of [types] whose first field is [first] (compared as plain text), anywhere or (when [deck] isn't
     * null) with a card in [deck], or in its subdecks too when [children].
     */
    static List<KelmaNote> duplicates(KelmaCollection collection, List<KelmaNoteType> types, String first,
            String deck, boolean children) {
        StringBuilder query = new StringBuilder("(");
        for (KelmaNoteType each : types) {
            if (each.getFields().isEmpty()) {
                continue;
            }
            if (query.length() > 1) {
                query.append(" or ");
            }
            query.append("(\"mid:").append(each.getId()).append("\" \"")
                    .append(escape(each.getFields().get(0))).append(':').append(escape(plain(first))).append("\")");
        }
        if (query.length() == 1) {
            return List.of();
        }
        query.append(')');
        if (deck != null) {
            query.append(" \"deck:").append(escape(deck)).append('"');
        }
        List<String> found = collection.searchNotes(query.toString());
        if (found.isEmpty()) {
            return List.of();
        }
        String wanted = plain(first);
        List<KelmaNote> repeats = new ArrayList<>();
        for (KelmaNote note : collection.notes(found)) {
            String value = note.getFields().values().stream().findFirst().orElse("");
            if (plain(value).equals(wanted) && (deck == null || children || collection.cards(note.getCardIds())
                    .stream().anyMatch(card -> card.getDeck().equalsIgnoreCase(deck)))) {
                repeats.add(note);
            }
        }
        return repeats;
    }

    /** A field's text as Anki compares first fields: without HTML, trimmed. */
    static String plain(String html) {
        return html.replaceAll("(?is)<[^>]*>", "").replace("&nbsp;", " ").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">").trim();
    }

    /** Text made literal in a search: Anki's special characters escaped. */
    static String escape(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            if ("\\\"*_:()".indexOf(c) >= 0) {
                out.append('\\');
            }
            out.append(c);
        }
        return out.toString();
    }
}
