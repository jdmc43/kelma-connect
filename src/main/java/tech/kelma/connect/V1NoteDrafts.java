package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaTemplate;

/**
 * API v1's {@code NoteInput}: a note to validate or create, and its checks. A content problem is an issue (the note
 * isn't valid); a wrong shape or a missing note type or deck is an error.
 */
final class V1NoteDrafts {
    private static final java.util.regex.Pattern IMAGE = java.util.regex.Pattern.compile("(?i)<img\\s[^>]*src=");
    static final String[] NOTE_INPUT = {"noteType", "deck", "fields", "tags", "duplicates", "rejectEmptyQuestions"};

    private final V1Context context;

    V1NoteDrafts(V1Context context) {
        this.context = context;
    }

    /** How repeats of the first field are judged: in the collection or a deck, for this note type or all. */
    record Duplicates(boolean allow, String deck, boolean children, boolean acrossNoteTypes) {
    }

    record Draft(KelmaNoteType type, KelmaDeck deck, Map<String, String> fields, List<String> tags,
            Duplicates duplicates, boolean rejectEmptyQuestions) {
        String first() {
            return type.getFields().isEmpty() ? "" : fields.getOrDefault(type.getFields().get(0), "");
        }
    }

    record Checked(Draft draft, List<Map<String, Object>> issues, List<KelmaNote> duplicates) {
        boolean valid() {
            return issues.isEmpty();
        }

        Map<String, Object> validation(Ids ids) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("valid", valid());
            result.put("issues", issues);
            result.put("duplicateNoteIds", duplicates.stream().map(note -> String.valueOf(ids.note(note.getGuid())))
                    .toList());
            return result;
        }
    }

    /** A {@code NoteInput} at [at] ("note", "notes/3"), or the method's own parameters. */
    Draft draft(V1Params note, String at) {
        String prefix = at.isEmpty() ? "" : at + "/";
        KelmaNoteType type = context.noteType(V1Params.reference(note.raw("noteType"), prefix + "noteType"));
        KelmaDeck deck = context.deck(V1Params.reference(note.raw("deck"), prefix + "deck"));
        Map<String, String> fields = V1Params.fieldValues(note.raw("fields"), prefix + "fields");
        List<String> tags = note.has("tags") ? strings(note.raw("tags"), prefix + "tags") : List.of();
        Duplicates duplicates = note.has("duplicates") ? duplicates(note.raw("duplicates"), prefix + "duplicates")
                : new Duplicates(false, null, false, false);
        return new Draft(type, deck, fields, tags, duplicates, note.bool("rejectEmptyQuestions", true));
    }

    private Duplicates duplicates(Object value, String at) {
        V1Params policy = V1Params.nested(value, at, "allow", "scope", "deck", "includeChildren", "acrossNoteTypes");
        String scope = policy.has("scope") ? policy.text("scope") : "collection";
        if (!scope.equals("collection") && !scope.equals("deck")) {
            throw V1Params.missing(at + "/scope", "\"collection\" or \"deck\"");
        }
        String deck = null;
        if (scope.equals("deck")) {
            if (!policy.has("deck")) {
                throw V1Params.missing(at + "/deck", "given for the deck scope");
            }
            deck = context.deck(V1Params.reference(policy.raw("deck"), at + "/deck")).getName();
        } else if (policy.has("deck")) {
            context.deck(V1Params.reference(policy.raw("deck"), at + "/deck"));
        }
        return new Duplicates(policy.bool("allow", false), deck, policy.bool("includeChildren", false),
                policy.bool("acrossNoteTypes", false));
    }

    static List<String> strings(Object value, String at) {
        if (!(value instanceof List<?> list) || list.stream().anyMatch(item -> !(item instanceof String))) {
            throw V1Params.missing(at, "an array of strings");
        }
        return list.stream().map(String.class::cast).toList();
    }

    /** The draft's issues, as Anki's note check finds them; [earlier] notes in the same batch count as repeats. */
    Checked check(Draft draft, List<Draft> earlier) {
        List<Map<String, Object>> issues = new ArrayList<>();
        List<String> names = draft.type().getFields();
        draft.fields().keySet().stream().filter(name -> !names.contains(name)).forEach(name ->
                issues.add(issue("unknownField", "The note type has no field named " + name + ".", name)));
        String first = draft.first();
        if (blank(first)) {
            issues.add(issue("emptyFirstField", "The first field is empty.", names.isEmpty() ? null : names.get(0)));
        }
        clozeIssues(draft, issues);
        if (draft.rejectEmptyQuestions() && !draft.type().getCloze() && emptyQuestions(draft)) {
            issues.add(issue("emptyQuestions", "Every card of this note would have an empty question.", null));
        }
        for (String tag : draft.tags()) {
            if (tag.isBlank() || tag.chars().anyMatch(Character::isWhitespace)) {
                issues.add(issue("invalidTag", "A tag can't be empty or hold spaces: \"" + tag + "\".", null));
            }
        }
        List<KelmaNote> repeats = List.of();
        if (!draft.duplicates().allow() && !blank(first)) {
            Duplicates scope = draft.duplicates();
            List<KelmaNoteType> types = scope.acrossNoteTypes() ? context.collection.noteTypes()
                    : List.of(draft.type());
            repeats = NoteInput.duplicates(context.collection, types, first, scope.deck(), scope.children());
            boolean inBatch = earlier.stream().anyMatch(other -> repeats(other, draft));
            if (!repeats.isEmpty() || inBatch) {
                issues.add(issue("duplicate", "Another note has the same first field.", names.get(0)));
            }
        }
        return new Checked(draft, issues, repeats);
    }

    private static boolean repeats(Draft earlier, Draft draft) {
        Duplicates scope = draft.duplicates();
        boolean sameType = scope.acrossNoteTypes() || earlier.type().getId() == draft.type().getId();
        boolean sameDeck = scope.deck() == null || earlier.deck().getName().equalsIgnoreCase(scope.deck())
                || (scope.children() && earlier.deck().getName().toLowerCase().startsWith(scope.deck().toLowerCase()
                + "::"));
        return sameType && sameDeck && NoteInput.plain(earlier.first()).equals(NoteInput.plain(draft.first()));
    }

    private static void clozeIssues(Draft draft, List<Map<String, Object>> issues) {
        List<String> names = draft.type().getFields();
        boolean anyCloze = draft.fields().values().stream().anyMatch(TemplateFields::hasCloze);
        if (!draft.type().getCloze()) {
            if (anyCloze) {
                issues.add(issue("notClozeNoteType", "Cloze deletions need a cloze note type.", null));
            }
            return;
        }
        List<String> clozeFields = new ArrayList<>();
        for (KelmaTemplate template : draft.type().getTemplates()) {
            TemplateFields.clozeFields(template.getFront(), names).forEach(clozeFields::add);
        }
        boolean filled = false;
        for (Map.Entry<String, String> field : draft.fields().entrySet()) {
            if (!TemplateFields.hasCloze(field.getValue())) {
                continue;
            }
            if (clozeFields.contains(field.getKey())) {
                filled = true;
            } else {
                issues.add(issue("notClozeField", "The note type doesn't show cloze deletions in "
                        + field.getKey() + ".", field.getKey()));
            }
        }
        if (!filled) {
            issues.add(issue("missingCloze", "A cloze note needs a cloze deletion such as {{c1::…}}.", null));
        }
    }

    /** Whether no template's question uses a field this note fills. */
    private static boolean emptyQuestions(Draft draft) {
        for (KelmaTemplate template : draft.type().getTemplates()) {
            for (String field : TemplateFields.used(template.getFront(), draft.type().getFields())) {
                if (!blank(draft.fields().getOrDefault(field, ""))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Whether a field shows nothing: no text and no image, as Anki judges an empty field. */
    static boolean blank(String html) {
        return NoteInput.plain(html).isEmpty() && !IMAGE.matcher(html).find();
    }

    private static Map<String, Object> issue(String type, String message, String field) {
        Map<String, Object> issue = new LinkedHashMap<>();
        issue.put("type", type);
        issue.put("message", message);
        if (field != null) {
            issue.put("field", field);
        }
        return issue;
    }

    /** The note's fields in its type's order, those not given empty. */
    static Map<String, String> allFields(Draft draft) {
        Map<String, String> fields = new LinkedHashMap<>();
        draft.type().getFields().forEach(name -> fields.put(name, draft.fields().getOrDefault(name, "")));
        return fields;
    }

    /** A {@code validationFailed} error with a note's issues. */
    static V1Error invalid(Checked checked) {
        return V1Error.validationFailed(checked.issues().get(0).get("message").toString())
                .with("issues", checked.issues());
    }
}
