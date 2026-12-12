package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaTemplate;

/** Anki-Connect's note-type (model) actions that read: names and ids, templates, styling, fields on templates. */
final class ModelActions {
    private static final Pattern REFERENCE = Pattern.compile("\\{\\{([^}]+)}}");

    private final Lookups lookups;

    ModelActions(Lookups lookups) {
        this.lookups = lookups;
    }

    void registerInto(LegacyApi api) {
        api.register("modelNamesAndIds", (params, call) -> Lookups.kelma(() -> {
            Map<String, Long> models = new LinkedHashMap<>();
            lookups.collection.noteTypes().forEach(type -> models.put(type.getName(), type.getId()));
            return models;
        }));
        api.register("findModelsById", (params, call) -> Lookups.kelma(() -> params.ids("modelIds").stream()
                .map(id -> CollectionActions.modelRecord(lookups.modelById(id))).toList()));
        api.register("findModelsByName", (params, call) -> Lookups.kelma(() -> params.list("modelNames").stream()
                .map(name -> CollectionActions.modelRecord(lookups.modelNamed(name))).toList()));
        api.register("modelNameFromId", (params, call) -> Lookups.kelma(() ->
                lookups.modelById(Params.integer(params.raw("modelId"), "modelId")).getName()));
        api.register("modelTemplates", (params, call) -> Lookups.kelma(() -> {
            Map<String, Object> templates = new LinkedHashMap<>();
            for (KelmaTemplate template : lookups.modelNamed(params.raw("modelName")).getTemplates()) {
                Map<String, Object> sides = new LinkedHashMap<>();
                sides.put("Front", template.getFront());
                sides.put("Back", template.getBack());
                templates.put(template.getName(), sides);
            }
            return templates;
        }));
        api.register("modelStyling", (params, call) -> Lookups.kelma(() ->
                Map.of("css", lookups.modelNamed(params.raw("modelName")).getCss())));
        api.register("modelFieldsOnTemplates", (params, call) -> Lookups.kelma(() ->
                fieldsOnTemplates(lookups.modelNamed(params.raw("modelName")))));
    }

    /** Each template's fields, on its front and on its back (its own, not the front's again). */
    private static Map<String, List<List<String>>> fieldsOnTemplates(KelmaNoteType type) {
        Map<String, List<List<String>>> templates = new LinkedHashMap<>();
        for (KelmaTemplate template : type.getTemplates()) {
            List<String> names = type.getFields();
            List<List<String>> sides = List.of(fields(template.getFront(), names), fields(template.getBack(), names));
            templates.put(template.getName(), sides);
        }
        return templates;
    }

    /** The note's fields a template shows: {{Field}}, {{cloze:Field}}, {{#Field}} and the like, each once. */
    static List<String> fields(String template, List<String> names) {
        Set<String> found = new LinkedHashSet<>();
        Matcher matcher = REFERENCE.matcher(template);
        while (matcher.find()) {
            String reference = matcher.group(1).trim();
            if (reference.startsWith("!")) {
                continue;
            }
            reference = reference.replaceFirst("^[#^/]", "").trim();
            String name = reference.substring(reference.lastIndexOf(':') + 1).trim();
            if (names.contains(name)) {
                found.add(name);
            }
        }
        return new ArrayList<>(found);
    }
}
