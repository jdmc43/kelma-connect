package tech.kelma.connect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaNoteTypeEdit;
import tech.kelma.plugin.KelmaTemplate;

/**
 * {@code noteTypes.editStructure}: the edits are checked in order on a copy of the note type's fields and templates,
 * then saved together with Kelma's note type editor, which keeps each card with its template. Kelma Review's editor
 * doesn't add, remove or reorder card templates yet; editing one (its name, question and answer) works.
 */
final class V1NoteTypeEdits {
    private static final String[] FIELD_PATCH = {"name", "fontFamily", "fontSize", "description", "sticky", "rtl",
        "plainText", "collapsed", "excludeFromSearch"};
    private static final String[] TEMPLATE_PATCH = {"name", "questionHtml", "answerHtml", "browserQuestionHtml",
        "browserAnswerHtml", "deck", "browserFontFamily", "browserFontSize"};

    private final V1Context context;

    V1NoteTypeEdits(V1Context context) {
        this.context = context;
    }

    Map<String, Object> apply(V1Params params) {
        KelmaNoteType type = context.noteType(params.reference("noteType"));
        List<Object> given = params.list("edits");
        if (given.isEmpty()) {
            throw V1Params.missing("edits", "at least one edit");
        }
        List<String> fields = new ArrayList<>(type.getFields());
        List<KelmaTemplate> templates = new ArrayList<>(type.getTemplates());
        List<KelmaNoteTypeEdit> changes = new ArrayList<>();
        for (int i = 0; i < given.size(); i++) {
            String at = "edits/" + i;
            if (!(given.get(i) instanceof Map<?, ?> edit) || !(edit.get("op") instanceof String op)) {
                throw V1Params.missing(at, "an edit with op");
            }
            try {
                KelmaNoteTypeEdit change = edit(op, given.get(i), at, fields, templates);
                if (change != null) {
                    changes.add(change);
                }
            } catch (V1Error failed) {
                throw failed.with("index", i);
            }
        }
        return V1Records.noteType(changes.isEmpty() ? type : context.collection.editNoteType(type.getId(), changes));
    }

    /** The Kelma edit for one, or null when it changes nothing Kelma keeps. */
    private static KelmaNoteTypeEdit edit(String op, Object value, String at, List<String> fields,
            List<KelmaTemplate> templates) {
        switch (op) {
            case "addField" -> {
                V1Params edit = V1Params.nested(value, at, "op", "field", "index");
                String name = V1Params.nested(edit.raw("field"), at + "/field", V1NoteTypes.FIELD_CONFIG)
                        .text("name");
                unique(name, fields, -1);
                int index = edit.has("index") ? (int) edit.integer("index", 0, 0, fields.size()) : fields.size();
                fields.add(index, name);
                return new KelmaNoteTypeEdit.AddField(name, edit.has("index") ? index : null);
            }
            case "updateField" -> {
                V1Params edit = V1Params.nested(value, at, "op", "name", "patch");
                int index = field(edit.text("name"), fields);
                V1Params patch = V1Params.nested(edit.raw("patch"), at + "/patch", FIELD_PATCH);
                String name = patch.has("name") ? patch.text("name") : fields.get(index);
                unique(name, fields, index);
                String from = fields.set(index, name);
                return from.equals(name) ? null : new KelmaNoteTypeEdit.RenameField(from, name);
            }
            case "moveField" -> {
                V1Params edit = V1Params.nested(value, at, "op", "name", "index");
                String name = edit.text("name");
                fields.remove(field(name, fields));
                int index = (int) edit.requiredInteger("index", 0, fields.size());
                fields.add(index, name);
                return new KelmaNoteTypeEdit.MoveField(name, index);
            }
            case "removeField" -> {
                V1Params edit = V1Params.nested(value, at, "op", "name");
                String name = edit.text("name");
                int index = field(name, fields);
                if (fields.size() == 1) {
                    throw V1Error.validationFailed("A note type needs a field.");
                }
                fields.remove(index);
                return new KelmaNoteTypeEdit.DeleteField(name);
            }
            case "updateTemplate" -> {
                V1Params edit = V1Params.nested(value, at, "op", "name", "patch");
                int index = template(edit.text("name"), templates);
                V1Params patch = V1Params.nested(edit.raw("patch"), at + "/patch", TEMPLATE_PATCH);
                if (patch.raw("deck") != null) {
                    throw V1Error.validationFailed("A card template can't have a deck of its own in Kelma.");
                }
                KelmaTemplate old = templates.get(index);
                String name = patch.has("name") ? patch.text("name") : old.getName();
                for (int i = 0; i < templates.size(); i++) {
                    if (i != index && V1NoteTypes.templateKey(templates.get(i).getName())
                            .equals(V1NoteTypes.templateKey(name))) {
                        throw V1Error.validationFailed("There is a card template named " + name + ".");
                    }
                }
                String question = patch.has("questionHtml") ? patch.optionalText("questionHtml") : old.getFront();
                String answer = patch.has("answerHtml") ? patch.optionalText("answerHtml") : old.getBack();
                templates.set(index, new KelmaTemplate(name, question, answer));
                return new KelmaNoteTypeEdit.SetTemplate(index, name, question, answer);
            }
            case "addTemplate", "moveTemplate", "removeTemplate" -> throw V1Error.unsupported(
                    "Kelma Review's note type editor doesn't add, remove or reorder card templates yet.");
            default -> throw V1Params.missing(at + "/op", "addField, updateField, moveField, removeField, "
                    + "addTemplate, updateTemplate, moveTemplate or removeTemplate");
        }
    }

    private static int field(String name, List<String> fields) {
        int index = fields.indexOf(name);
        if (index < 0) {
            throw V1Error.notFound("No field named " + name + ".");
        }
        return index;
    }

    private static int template(String name, List<KelmaTemplate> templates) {
        for (int i = 0; i < templates.size(); i++) {
            if (templates.get(i).getName().equals(name)) {
                return i;
            }
        }
        throw V1Error.notFound("No card template named " + name + ".");
    }

    /** Fails when [name] repeats another field's (any but the one at [except]) as Anki compares them. */
    private static void unique(String name, List<String> fields, int except) {
        for (int i = 0; i < fields.size(); i++) {
            if (i != except && V1NoteTypes.fieldKey(fields.get(i)).equals(V1NoteTypes.fieldKey(name))) {
                throw V1Error.validationFailed("There is a field named " + fields.get(i) + ".");
            }
        }
    }
}
