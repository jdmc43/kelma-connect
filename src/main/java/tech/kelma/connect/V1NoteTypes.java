package tech.kelma.connect;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tech.kelma.plugin.KelmaNewNoteType;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaNoteTypeEdit;
import tech.kelma.plugin.KelmaTemplate;

/**
 * API v1's note types. Kelma keeps a note type's fields, card templates and CSS, and sorts notes by their first
 * field; Anki's display settings (field fonts, Browse appearance) are accepted and not kept, while settings that
 * would change cards (a sort field, LaTeX, a template's deck) must keep Kelma's values. Kelma Review's editor
 * doesn't add, remove or reorder card templates yet.
 */
final class V1NoteTypes {
    static final String[] FIELD_CONFIG = {"name", "fontFamily", "fontSize", "description", "sticky", "rtl",
        "plainText", "collapsed", "excludeFromSearch"};
    static final String[] TEMPLATE_CONFIG = {"name", "questionHtml", "answerHtml", "browserQuestionHtml",
        "browserAnswerHtml", "deck", "browserFontFamily", "browserFontSize"};

    private final V1Context context;
    private final V1NoteTypeEdits edits;

    V1NoteTypes(V1Context context) {
        this.context = context;
        this.edits = new V1NoteTypeEdits(context);
    }

    void registerInto(V1Api api) {
        api.read("noteTypes.list", params -> context.collection.noteTypes().stream()
                .sorted(Comparator.comparing(KelmaNoteType::getName))
                .map(type -> V1Records.summary(Ids.noteType(type.getId()), type.getName())).toList());
        api.read("noteTypes.get", params -> V1Records.noteType(context.noteType(params.reference("noteType"))))
                .takes("noteType!");
        api.write("noteTypes.create", this::create).takes("name!", "kind", "fields!", "templates!", "css",
                "sortField", "latexHeader", "latexFooter", "latexSvg");
        api.write("noteTypes.update", this::update).takes("noteType!", "patch!");
        api.write("noteTypes.editStructure", edits::apply).takes("noteType!", "edits!");
        api.read("noteTypes.getTemplateUsage", params -> usage(context.noteType(params.reference("noteType"))))
                .takes("noteType!");
        api.write("noteTypes.replaceText", this::replaceText).takes("find!", "replace!", "noteTypes", "allNoteTypes",
                "targets");
        api.write("noteTypes.deleteUnused", this::deleteUnused).takes("noteTypes!");
    }

    /** A field name as Anki compares them: NFC, any case, without surrounding spaces, :{}" or a leading #, / or ^. */
    static String fieldKey(String name) {
        String key = Normalizer.normalize(name, Normalizer.Form.NFC).replaceAll("[:{}\"]", "").trim();
        while (!key.isEmpty() && "#/^".indexOf(key.charAt(0)) >= 0) {
            key = key.substring(1).trim();
        }
        return key.toLowerCase(Locale.ROOT);
    }

    /** A card template's name as Anki compares them: NFC, any case. */
    static String templateKey(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    private Map<String, Object> create(V1Params params) {
        String name = params.text("name");
        if (context.collection.noteTypes().stream().anyMatch(type -> type.getName().trim()
                .equalsIgnoreCase(name.trim()))) {
            throw V1Error.conflict("There is a note type named " + name + ".");
        }
        String kind = params.has("kind") ? params.text("kind") : "normal";
        if (!kind.equals("normal") && !kind.equals("cloze")) {
            throw V1Params.missing("kind", "\"normal\" or \"cloze\"");
        }
        List<String> fields = new ArrayList<>();
        Set<String> fieldKeys = new HashSet<>();
        List<Object> givenFields = params.list("fields");
        for (int i = 0; i < givenFields.size(); i++) {
            String field = V1Params.nested(givenFields.get(i), "fields/" + i, FIELD_CONFIG).text("name");
            if (!fieldKeys.add(fieldKey(field))) {
                throw V1Error.validationFailed("Two fields are named " + field + ".").with("pointer", "/fields/" + i);
            }
            fields.add(field);
        }
        List<KelmaTemplate> templates = new ArrayList<>();
        Set<String> templateKeys = new HashSet<>();
        List<Object> givenTemplates = params.list("templates");
        for (int i = 0; i < givenTemplates.size(); i++) {
            KelmaTemplate template = template(givenTemplates.get(i), "templates/" + i);
            if (!templateKeys.add(templateKey(template.getName()))) {
                throw V1Error.validationFailed("Two card templates are named " + template.getName() + ".")
                        .with("pointer", "/templates/" + i);
            }
            templates.add(template);
        }
        if (fields.isEmpty() || templates.isEmpty()) {
            throw V1Error.invalidParams("A note type needs a field and a card template.").with("pointer", "/fields");
        }
        boolean cloze = kind.equals("cloze");
        if (cloze && (templates.size() != 1 || TemplateFields.clozeFields(templates.get(0).getFront(), fields)
                .isEmpty())) {
            throw V1Error.validationFailed("A cloze note type has one card template, whose question uses "
                    + "{{cloze:Field}}.");
        }
        kelmaKeeps(params, fields.get(0));
        String css = params.has("css") ? params.optionalText("css") : "";
        return V1Records.noteType(context.collection.createNoteType(
                new KelmaNewNoteType(name, fields, templates, css, cloze)));
    }

    /** A {@code TemplateConfig}; its Browse appearance isn't kept, and a deck of its own must be null. */
    static KelmaTemplate template(Object value, String at) {
        V1Params template = V1Params.nested(value, at, TEMPLATE_CONFIG);
        if (template.raw("deck") != null) {
            throw V1Error.validationFailed("Kelma puts a note's cards in the deck the note is added to; a card "
                    + "template can't have a deck of its own.").with("pointer", "/" + at + "/deck");
        }
        String question = template.optionalText("questionHtml");
        String answer = template.optionalText("answerHtml");
        if (question == null || answer == null) {
            throw V1Params.missing(at, "a template with questionHtml and answerHtml");
        }
        return new KelmaTemplate(template.text("name"), question, answer);
    }

    /** Fails unless the sort field and LaTeX settings, when given, are Kelma's: the first field, and none. */
    static void kelmaKeeps(V1Params params, String firstField) {
        if (params.has("sortField") && !params.text("sortField").equals(firstField)) {
            throw V1Error.validationFailed("Kelma sorts notes by their first field, " + firstField + ".")
                    .with("pointer", "/sortField");
        }
        for (String key : List.of("latexHeader", "latexFooter")) {
            String value = params.optionalText(key);
            if (value != null && !value.isEmpty()) {
                throw V1Error.validationFailed("Kelma doesn't render LaTeX.").with("pointer", "/" + key);
            }
        }
        if (params.bool("latexSvg", false)) {
            throw V1Error.validationFailed("Kelma doesn't render LaTeX.").with("pointer", "/latexSvg");
        }
    }

    private Map<String, Object> update(V1Params params) {
        KelmaNoteType type = context.noteType(params.reference("noteType"));
        V1Params patch = V1Params.nested(params.raw("patch"), "patch", "name", "css", "sortField", "latexHeader",
                "latexFooter", "latexSvg");
        if (patch.asMap().isEmpty()) {
            throw V1Error.invalidParams("The patch is empty.").with("pointer", "/patch");
        }
        kelmaKeeps(patch, type.getFields().isEmpty() ? "" : type.getFields().get(0));
        List<KelmaNoteTypeEdit> changes = new ArrayList<>();
        if (patch.has("name") && !patch.text("name").equals(type.getName())) {
            changes.add(new KelmaNoteTypeEdit.Rename(patch.text("name")));
        }
        String css = patch.optionalText("css");
        if (css != null && !css.equals(type.getCss())) {
            changes.add(new KelmaNoteTypeEdit.SetCss(css));
        }
        return V1Records.noteType(changes.isEmpty() ? type : context.collection.editNoteType(type.getId(), changes));
    }

    private static List<Map<String, Object>> usage(KelmaNoteType type) {
        List<Map<String, Object>> usage = new ArrayList<>();
        for (KelmaTemplate template : type.getTemplates()) {
            usage.add(V1Records.object("templateName", template.getName(),
                    "questionFields", TemplateFields.used(template.getFront(), type.getFields()),
                    "answerFields", TemplateFields.used(template.getBack(), type.getFields())));
        }
        return usage;
    }

    /** Replaces text in questions, answers or CSS; counts the note types changed. */
    private Map<String, Object> replaceText(V1Params params) {
        String find = params.text("find");
        String replace = params.optionalText("replace");
        if (replace == null) {
            throw V1Params.missing("replace", "a string");
        }
        boolean all = params.bool("allNoteTypes", false);
        if (params.has("noteTypes") == params.has("allNoteTypes") || (params.has("allNoteTypes") && !all)) {
            throw V1Error.invalidParams("Give noteTypes, or allNoteTypes: true.").with("pointer", "/noteTypes");
        }
        List<String> targets = params.has("targets") ? params.strings("targets") : List.of("question", "answer", "css");
        if (targets.isEmpty() || new HashSet<>(targets).size() != targets.size()
                || !List.of("question", "answer", "css").containsAll(targets)) {
            throw V1Params.missing("targets", "distinct \"question\", \"answer\" or \"css\"");
        }
        List<KelmaNoteType> types = all ? context.collection.noteTypes()
                : params.references("noteTypes").stream().map(context::noteType).distinct().toList();
        int changed = 0;
        for (KelmaNoteType type : types) {
            List<KelmaNoteTypeEdit> changes = new ArrayList<>();
            for (int i = 0; i < type.getTemplates().size(); i++) {
                KelmaTemplate template = type.getTemplates().get(i);
                String front = targets.contains("question") ? template.getFront().replace(find, replace)
                        : template.getFront();
                String back = targets.contains("answer") ? template.getBack().replace(find, replace)
                        : template.getBack();
                if (!front.equals(template.getFront()) || !back.equals(template.getBack())) {
                    changes.add(new KelmaNoteTypeEdit.SetTemplate(i, template.getName(), front, back));
                }
            }
            if (targets.contains("css") && type.getCss().contains(find)) {
                changes.add(new KelmaNoteTypeEdit.SetCss(type.getCss().replace(find, replace)));
            }
            if (!changes.isEmpty()) {
                context.collection.editNoteType(type.getId(), changes);
                changed++;
            }
        }
        return Map.of("changedCount", changed);
    }

    /** Deletes note types no note uses, as the Note types screen does (Kelma Review after 1.0.33). */
    private Map<String, Object> deleteUnused(V1Params params) {
        List<V1Params.Reference> references = params.references("noteTypes");
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < references.size(); i++) {
            V1Params.Reference reference = references.get(i);
            items.add(V1Context.item(i, () -> {
                KelmaNoteType type = context.noteType(reference);
                int uses = context.collection.searchNotes("\"mid:" + type.getId() + "\"").size();
                if (uses > 0) {
                    throw V1Error.conflict(uses + " notes use " + type.getName() + ".").with("noteCount", uses);
                }
                try {
                    context.collection.deleteNoteType(type.getId());
                } catch (LinkageError older) {
                    throw V1Error.unsupported("Deleting note types needs a newer Kelma Review.");
                }
                return V1Context.ack(true);
            }));
        }
        return V1Context.items(items);
    }
}
