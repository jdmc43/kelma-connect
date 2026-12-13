package tech.kelma.connect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaNoteTypeEdit;
import tech.kelma.plugin.KelmaTemplate;

/**
 * Anki-Connect's note type (model) changes, made with Kelma's note type editor: templates, styling and fields.
 * Adding a card template makes its cards and removing one deletes them (Kelma Review 1.0.34 and later); Kelma
 * keeps templates in the order they were added, so they aren't repositioned.
 */
final class ModelEditActions {
    private final Lookups lookups;

    ModelEditActions(Lookups lookups) {
        this.lookups = lookups;
    }

    void registerInto(LegacyApi api) {
        api.register("updateModelTemplates", (params, call) -> Lookups.kelma(() -> {
            Map<?, ?> model = object(params.raw("model"), "model");
            KelmaNoteType type = lookups.modelNamed(model.get("name"));
            edit(type, templateEdits(type, object(model.get("templates"), "templates")));
            return null;
        }));
        api.register("updateModelStyling", (params, call) -> Lookups.kelma(() -> {
            Map<?, ?> model = object(params.raw("model"), "model");
            KelmaNoteType type = lookups.modelNamed(model.get("name"));
            edit(type, List.of(new KelmaNoteTypeEdit.SetCss(text(model.get("css"), "css"))));
            return null;
        }));
        api.register("findAndReplaceInModels", (params, call) -> Lookups.kelma(() ->
                findAndReplace(params.has("model") ? Params.of(params.raw("model")) : params)));
        api.register("modelTemplateRename", (params, call) -> Lookups.kelma(() -> {
            KelmaNoteType type = lookups.modelNamed(params.raw("modelName"));
            int index = template(type, params.text("oldTemplateName"));
            KelmaTemplate template = type.getTemplates().get(index);
            String name = params.text("newTemplateName");
            edit(type, List.of(
                    new KelmaNoteTypeEdit.SetTemplate(index, name, template.getFront(), template.getBack())));
            return null;
        }));
        api.register("modelTemplateAdd", (params, call) -> Lookups.kelma(() -> {
            KelmaNoteType type = lookups.modelNamed(params.raw("modelName"));
            Map<?, ?> template = object(params.raw("template"), "template");
            String name = text(template.get("Name"), "Name");
            if (type.getTemplates().stream().anyMatch(each -> each.getName().equals(name))) {
                throw new ActionError("Template name already exists: " + name);
            }
            templateEdit(type, new KelmaNoteTypeEdit.AddTemplate(name, side(template.get("Front"), ""),
                    side(template.get("Back"), "")));
            return null;
        }));
        api.register("modelTemplateRemove", (params, call) -> Lookups.kelma(() -> {
            KelmaNoteType type = lookups.modelNamed(params.raw("modelName"));
            templateEdit(type, new KelmaNoteTypeEdit.DeleteTemplate(template(type, params.text("templateName"))));
            return null;
        }));
        api.register("modelFieldRename", (params, call) -> Lookups.kelma(() -> {
            String from = params.text("oldFieldName");
            String to = params.text("newFieldName");
            edit(lookups.modelNamed(params.raw("modelName")), List.of(new KelmaNoteTypeEdit.RenameField(from, to)));
            return null;
        }));
        api.register("modelFieldReposition", (params, call) -> Lookups.kelma(() -> {
            KelmaNoteType type = lookups.modelNamed(params.raw("modelName"));
            int last = type.getFields().size() - 1;
            int index = position(Params.integer(params.raw("index"), "index"), last);
            edit(type, List.of(new KelmaNoteTypeEdit.MoveField(params.text("fieldName"), index)));
            return null;
        }));
        api.register("modelFieldAdd", (params, call) -> Lookups.kelma(() -> addField(params)));
        api.register("modelFieldRemove", (params, call) -> Lookups.kelma(() -> {
            edit(lookups.modelNamed(params.raw("modelName")),
                    List.of(new KelmaNoteTypeEdit.DeleteField(params.text("fieldName"))));
            return null;
        }));
    }

    /** A template added or removed, which Kelma Review 1.0.33's editor can't do. */
    private void templateEdit(KelmaNoteType type, KelmaNoteTypeEdit edit) {
        try {
            edit(type, List.of(edit));
        } catch (LinkageError older) {
            throw new ActionError("Adding and removing card templates needs a newer Kelma Review");
        }
    }

    private void edit(KelmaNoteType type, List<KelmaNoteTypeEdit> edits) {
        if (!edits.isEmpty()) {
            lookups.collection.editNoteType(type.getId(), edits);
        }
    }

    /** The sides given for templates that exist; an unknown template name or an empty side is ignored. */
    private static List<KelmaNoteTypeEdit> templateEdits(KelmaNoteType type, Map<?, ?> templates) {
        List<KelmaNoteTypeEdit> edits = new ArrayList<>();
        List<KelmaTemplate> current = type.getTemplates();
        for (int index = 0; index < current.size(); index++) {
            KelmaTemplate template = current.get(index);
            if (templates.get(template.getName()) instanceof Map<?, ?> sides) {
                String front = side(sides.get("Front"), template.getFront());
                String back = side(sides.get("Back"), template.getBack());
                edits.add(new KelmaNoteTypeEdit.SetTemplate(index, template.getName(), front, back));
            }
        }
        return edits;
    }

    private static String side(Object given, String current) {
        return given instanceof String text && !text.isEmpty() ? text : current;
    }

    /** Replaces text in the chosen parts of a note type; 1 when it changed, else 0. */
    private int findAndReplace(Params params) {
        KelmaNoteType type = lookups.modelNamed(params.raw("modelName"));
        String find = params.text("findText");
        String replace = params.text("replaceText");
        boolean fronts = params.bool("front", true);
        boolean backs = params.bool("back", true);
        List<KelmaNoteTypeEdit> edits = new ArrayList<>();
        for (int index = 0; index < type.getTemplates().size(); index++) {
            KelmaTemplate template = type.getTemplates().get(index);
            String front = fronts ? template.getFront().replace(find, replace) : template.getFront();
            String back = backs ? template.getBack().replace(find, replace) : template.getBack();
            if (!front.equals(template.getFront()) || !back.equals(template.getBack())) {
                edits.add(new KelmaNoteTypeEdit.SetTemplate(index, template.getName(), front, back));
            }
        }
        String css = params.bool("css", true) ? type.getCss().replace(find, replace) : type.getCss();
        if (!css.equals(type.getCss())) {
            edits.add(new KelmaNoteTypeEdit.SetCss(css));
        }
        edit(type, edits);
        return edits.isEmpty() ? 0 : 1;
    }

    /** A field that exists by exactly this name is only moved, and only when an index is given. */
    private Object addField(Params params) {
        KelmaNoteType type = lookups.modelNamed(params.raw("modelName"));
        String name = params.text("fieldName");
        Object index = params.raw("index");
        if (type.getFields().contains(name)) {
            if (index != null) {
                int position = position(Params.integer(index, "index"), type.getFields().size() - 1);
                edit(type, List.of(new KelmaNoteTypeEdit.MoveField(name, position)));
            }
            return null;
        }
        Integer position = index == null ? null : position(Params.integer(index, "index"), type.getFields().size());
        edit(type, List.of(new KelmaNoteTypeEdit.AddField(name, position)));
        return null;
    }

    /** An index from 0; past the end means last. */
    private static int position(long index, int last) {
        if (index < 0) {
            throw new ActionError("index must be 0 or more");
        }
        return (int) Math.min(index, last);
    }

    private static int template(KelmaNoteType type, String name) {
        for (int index = 0; index < type.getTemplates().size(); index++) {
            if (type.getTemplates().get(index).getName().equals(name)) {
                return index;
            }
        }
        throw new ActionError("template was not found: " + name);
    }

    private static Map<?, ?> object(Object value, String name) {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw new ActionError(name + " must be an object");
    }

    private static String text(Object value, String name) {
        if (value instanceof String text) {
            return text;
        }
        throw new ActionError(name + " must be text");
    }
}
