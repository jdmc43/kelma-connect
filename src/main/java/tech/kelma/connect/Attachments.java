package tech.kelma.connect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaNoteType;

/**
 * A note's {@code audio}, {@code video} and {@code picture} files: each stored in Kelma's media, then referenced at the
 * end of the fields it names ({@code [sound:...]}, or {@code <img src="...">} for a picture).
 */
final class Attachments {
    private static final List<String> KINDS = List.of("audio", "video", "picture");

    private Attachments() {
    }

    /** Whether an attachment goes into [field]. */
    static boolean target(Map<?, ?> note, List<String> names, String field) {
        if (field == null) {
            return false;
        }
        for (Map<?, ?> item : items(note)) {
            if (targets(item, names).contains(field)) {
                return true;
            }
        }
        return false;
    }

    /** Anki-Connect's words for a note whose first field is empty, naming fields the note type doesn't have. */
    static String emptyMessage(KelmaNoteType type, List<String> unknown) {
        if (unknown.isEmpty()) {
            return "cannot create note because it is empty";
        }
        List<String> quoted = unknown.stream().map(name -> "\"" + name + "\"").toList();
        return "cannot create note because it is empty (unknown fields for model \"" + type.getName() + "\": "
                + String.join(", ", quoted) + ")";
    }

    /**
     * Stores each file and appends its reference to its fields in [fields]. A file that can't be read leaves its
     * reason (HTML-escaped) in those fields, as Anki-Connect does; one whose MD5 is its {@code skipHash} is skipped.
     */
    static void store(KelmaCollection collection, Map<?, ?> note, List<String> names, Map<String, String> fields) {
        for (String kind : KINDS) {
            for (Map<?, ?> item : items(note.get(kind))) {
                List<String> targets = targets(item, names);
                if (!(item.get("filename") instanceof String filename) || filename.isBlank()) {
                    throw new ActionError(kind + " needs a filename");
                }
                String reference;
                try {
                    byte[] bytes = MediaSources.read(item);
                    if (item.get("skipHash") instanceof String skip && skip.equalsIgnoreCase(MediaSources.md5(bytes))) {
                        continue;
                    }
                    String stored = collection.storeMedia(filename, bytes);
                    reference = kind.equals("picture") ? "<img src=\"" + stored + "\">" : "[sound:" + stored + "]";
                } catch (ActionError unreadable) {
                    reference = escapeHtml(unreadable.getMessage());
                }
                for (String target : targets) {
                    fields.merge(target, reference, String::concat);
                }
            }
        }
    }

    private static List<Map<?, ?>> items(Map<?, ?> note) {
        List<Map<?, ?>> all = new ArrayList<>();
        KINDS.forEach(kind -> all.addAll(items(note.get(kind))));
        return all;
    }

    private static List<Map<?, ?>> items(Object given) {
        List<Map<?, ?>> items = new ArrayList<>();
        if (given instanceof Map<?, ?> one) {
            items.add(one);
        } else if (given instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    items.add(map);
                }
            }
        }
        return items;
    }

    /** The fields a file goes into: a name or a list of names, matched as field keys are; each once. */
    private static List<String> targets(Map<?, ?> item, List<String> names) {
        Object given = item.get("fields");
        List<?> keys = given instanceof List<?> list ? list : given == null ? List.of() : List.of(given);
        List<String> targets = new ArrayList<>();
        for (Object key : keys) {
            String name = NoteInput.fieldName(String.valueOf(key), names);
            if (name != null && !targets.contains(name)) {
                targets.add(name);
            }
        }
        return targets;
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
