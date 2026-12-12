package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import tech.kelma.plugin.KelmaAddedNote;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaNewNoteType;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaScreens;
import tech.kelma.plugin.KelmaTemplate;

/**
 * Anki-Connect's legacy actions over Kelma Review's collection: decks, note types, notes, cards, media and the
 * Browse and Add screens, with Anki-Connect's parameters, results and error words.
 */
final class CollectionActions {
    private final Lookups lookups;
    private final KelmaCollection collection;
    private final KelmaScreens screens;
    private final Ids ids;

    CollectionActions(Lookups lookups, KelmaScreens screens) {
        this.lookups = lookups;
        this.collection = lookups.collection;
        this.screens = screens;
        this.ids = lookups.ids;
    }

    /** Every action KelmaConnect answers with Kelma's collection and screens, on [api]. */
    static void registerAll(LegacyApi api, KelmaCollection collection, KelmaScreens screens) {
        Lookups lookups = new Lookups(collection, new Ids());
        new CollectionActions(lookups, screens).registerInto(api);
        new NoteActions(lookups).registerInto(api);
        new CardActions(lookups).registerInto(api);
        new ModelActions(lookups).registerInto(api);
        new ReviewActions(lookups).registerInto(api);
        new DeckConfigActions(lookups).registerInto(api);
        new ModelEditActions(lookups).registerInto(api);
    }

    void registerInto(LegacyApi api) {
        api.register("deckNames", (params, call) -> Lookups.kelma(() -> deckNames()));
        api.register("createDeck", (params, call) -> Lookups.kelma(() -> createDeck(params.text("deck"))));
        api.register("modelNames", (params, call) ->
                Lookups.kelma(() -> collection.noteTypes().stream().map(KelmaNoteType::getName).toList()));
        api.register("modelFieldNames", (params, call) -> Lookups.kelma(() -> modelFieldNames(params)));
        api.register("createModel", (params, call) -> Lookups.kelma(() -> createModel(params)));
        api.register("findNotes", (params, call) -> Lookups.kelma(() -> findNotes(params.optionalText("query"))));
        api.register("findCards", (params, call) ->
                Lookups.kelma(() -> guiFound(params.optionalText("query"))));
        api.register("notesInfo", (params, call) -> Lookups.kelma(() -> notesInfo(params)));
        api.register("notesModTime", (params, call) -> Lookups.kelma(() -> notesModTime(params.ids("notes"))));
        api.register("cardsInfo", (params, call) -> Lookups.kelma(() -> cardsInfo(params)));
        api.register("cardsModTime", (params, call) -> Lookups.kelma(() -> cardsModTime(params.ids("cards"))));
        api.register("areSuspended", (params, call) -> Lookups.kelma(() -> areSuspended(params.ids("cards"))));
        api.register("addNote", (params, call) ->
                Lookups.kelma(() -> NoteChecks.add(lookups, NoteChecks.check(lookups, params.raw("note")))));
        api.register("updateNoteFields", (params, call) ->
                Lookups.kelma(() -> updateNoteFields(NoteInput.of(params.raw("note")))));
        api.register("addTags", (params, call) -> Lookups.kelma(() -> addTags(params)));
        api.register("storeMediaFile", (params, call) -> Lookups.kelma(() -> storeMediaFile(params)));
        api.register("guiBrowse", (params, call) -> Lookups.kelma(() -> guiBrowse(params.optionalText("query"))));
        api.register("guiAddCards", (params, call) -> Lookups.kelma(() -> guiAddCards(params.raw("note"))));
    }

    private List<String> deckNames() {
        return collection.decks().stream().map(KelmaDeck::getName).toList();
    }

    private long createDeck(String name) {
        if (deckNames().stream().noneMatch(name::equalsIgnoreCase)) {
            collection.createDeck(name);
        }
        return Ids.of(name);
    }

    private List<String> modelFieldNames(Params params) {
        Object name = params.raw("modelName");
        if (!(name instanceof String text) || text.isEmpty()) {
            throw new ActionError("model was not found: " + name);
        }
        return NoteInput.noteType(collection, text).getFields();
    }

    private Map<String, Object> createModel(Params params) {
        List<String> fields = params.list("inOrderFields").stream().map(String::valueOf).toList();
        List<KelmaTemplate> templates = new ArrayList<>();
        for (Object item : params.list("cardTemplates")) {
            if (!(item instanceof Map<?, ?> template)) {
                throw new ActionError("cardTemplates must be objects with Front and Back");
            }
            String name = template.get("Name") instanceof String given ? given : "Card " + (templates.size() + 1);
            templates.add(new KelmaTemplate(name, text(template, "Front"), text(template, "Back")));
        }
        String css = params.optionalText("css");
        KelmaNoteType made = collection.createNoteType(new KelmaNewNoteType(
                params.text("modelName"), fields, templates, css == null ? "" : css, params.bool("isCloze", false)));
        return modelRecord(made);
    }

    private static String text(Map<?, ?> map, String key) {
        return map.get(key) instanceof String value ? value : "";
    }

    /** A note type as Anki-Connect's legacy note-type dictionary shows one. */
    static Map<String, Object> modelRecord(KelmaNoteType type) {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("id", type.getId());
        model.put("name", type.getName());
        model.put("type", type.getCloze() ? 1 : 0);
        List<Map<String, Object>> fields = new ArrayList<>();
        for (String field : type.getFields()) {
            fields.add(Map.of("name", field, "ord", fields.size()));
        }
        model.put("flds", fields);
        List<Map<String, Object>> templates = new ArrayList<>();
        for (KelmaTemplate template : type.getTemplates()) {
            Map<String, Object> tmpl = new LinkedHashMap<>();
            tmpl.put("name", template.getName());
            tmpl.put("ord", templates.size());
            tmpl.put("qfmt", template.getFront());
            tmpl.put("afmt", template.getBack());
            templates.add(tmpl);
        }
        model.put("tmpls", templates);
        model.put("css", type.getCss());
        return model;
    }

    private List<Long> findNotes(String query) {
        return collection.searchNotes(Lookups.query(query)).stream().map(ids::note).toList();
    }

    private List<Map<String, Object>> notesInfo(Params params) {
        List<String> guids = params.has("notes") ? lookups.guids(params.ids("notes"))
                : collection.searchNotes(Lookups.query(params.optionalText("query")));
        Map<String, KelmaNote> notes = lookups.notesByGuid(guids);
        Map<Long, String> modelNames = lookups.modelNames();
        List<Map<String, Object>> records = new ArrayList<>();
        for (String guid : guids) {
            KelmaNote note = guid == null ? null : notes.get(guid);
            if (note == null) {
                records.add(Map.of());
                continue;
            }
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("noteId", ids.note(note.getGuid()));
            record.put("profile", "Kelma");
            record.put("tags", note.getTags());
            record.put("fields", fieldRecords(note));
            record.put("modelName", modelNames.getOrDefault(note.getNoteTypeId(), ""));
            record.put("mod", note.getModifiedAtMillis() / 1000);
            record.put("cards", lookups.cardNumbers(note.getCardIds()));
            records.add(record);
        }
        return records;
    }

    /** {@code {"Front": {"value": "...", "order": 0}, ...}}, in the note type's order. */
    private static Map<String, Object> fieldRecords(KelmaNote note) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (Map.Entry<String, String> field : note.getFields().entrySet()) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("value", field.getValue());
            value.put("order", fields.size());
            fields.put(field.getKey(), value);
        }
        return fields;
    }

    private List<Map<String, Object>> notesModTime(List<Long> noteIds) {
        List<String> guids = lookups.guids(noteIds);
        Map<String, KelmaNote> notes = lookups.notesByGuid(guids);
        List<Map<String, Object>> records = new ArrayList<>();
        for (String guid : guids) {
            KelmaNote note = guid == null ? null : notes.get(guid);
            records.add(note == null ? Map.of()
                    : orderedMap("noteId", ids.note(guid), "mod", note.getModifiedAtMillis() / 1000));
        }
        return records;
    }

    private List<Map<String, Object>> cardsInfo(Params params) {
        List<Long> numbers = params.ids("cards");
        List<Long> cardIds = lookups.cardIds(numbers);
        List<Object> wanted = params.has("fields") ? params.list("fields") : null;
        Map<Long, KelmaCardInfo> cards = cards(cardIds);
        List<String> noteGuids = cards.values().stream().map(KelmaCardInfo::getNoteGuid).toList();
        Map<String, KelmaNote> notes = lookups.notesByGuid(noteGuids);
        Map<Long, String> modelNames = lookups.modelNames();
        List<Map<String, Object>> records = new ArrayList<>();
        for (int i = 0; i < cardIds.size(); i++) {
            KelmaCardInfo card = cards.get(cardIds.get(i));
            KelmaNote note = card == null ? null : notes.get(card.getNoteGuid());
            if (note == null) {
                records.add(Map.of());
                continue;
            }
            boolean sides = wanted == null || wanted.contains("question") || wanted.contains("answer")
                    || wanted.contains("css");
            boolean next = wanted == null || wanted.contains("nextReviews");
            Map<String, Object> record = CardRecords.of(card, numbers.get(i),
                    modelNames.getOrDefault(note.getNoteTypeId(), ""), ids.note(note.getGuid()), fieldRecords(note),
                    sides ? collection.render(card.getId()) : null, next ? collection.nextReviews(card.getId()) : null);
            if (wanted != null) {
                record.keySet().retainAll(wanted);
            }
            records.add(record);
        }
        return records;
    }

    private Map<Long, KelmaCardInfo> cards(List<Long> cardIds) {
        return collection.cards(cardIds.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(KelmaCardInfo::getId, Function.identity()));
    }

    private List<Map<String, Object>> cardsModTime(List<Long> numbers) {
        List<Long> cardIds = lookups.cardIds(numbers);
        Map<Long, KelmaCardInfo> cards = cards(cardIds);
        List<Map<String, Object>> records = new ArrayList<>();
        for (int i = 0; i < cardIds.size(); i++) {
            KelmaCardInfo card = cards.get(cardIds.get(i));
            records.add(card == null ? Map.of()
                    : orderedMap("cardId", numbers.get(i), "mod", card.getModifiedAtMillis() / 1000));
        }
        return records;
    }

    private List<Boolean> areSuspended(List<Long> numbers) {
        Map<Long, KelmaCardInfo> cards = cards(lookups.cardIds(numbers));
        List<Boolean> suspended = new ArrayList<>();
        for (long id : lookups.cardIds(numbers)) {
            KelmaCardInfo card = cards.get(id);
            suspended.add(card == null ? null : card.getSuspended());
        }
        return suspended;
    }

    private Object updateNoteFields(Map<?, ?> input) {
        String guid = ids.noteGuid(Params.integer(input.get("id"), "id"), () -> collection.searchNotes(""));
        List<KelmaNote> found = guid == null ? List.of() : collection.notes(List.of(guid));
        if (found.isEmpty()) {
            throw new ActionError("Note was not found: " + input.get("id"));
        }
        KelmaNote note = found.get(0);
        List<String> names = new ArrayList<>(note.getFields().keySet());
        Map<String, String> fields = NoteInput.fields(input.get("fields"), names, new ArrayList<>());
        Map<String, String> withMedia = new LinkedHashMap<>(note.getFields());
        withMedia.putAll(fields);
        Attachments.store(collection, input, names, withMedia);
        names.forEach(name -> {
            if (!withMedia.get(name).equals(note.getFields().get(name))) {
                fields.put(name, withMedia.get(name));
            }
        });
        if (!fields.isEmpty()) {
            collection.updateNote(guid, fields, null);
        }
        return null;
    }

    private Object addTags(Params params) {
        List<String> guids = lookups.guids(params.ids("notes")).stream().filter(java.util.Objects::nonNull).toList();
        List<String> tags = NoteInput.tags(params.raw("tags"));
        if (params.bool("add", true)) {
            collection.addTags(guids, tags);
        } else {
            collection.removeTags(guids, tags);
        }
        return null;
    }

    private String storeMediaFile(Params params) {
        String filename = params.text("filename");
        byte[] bytes = MediaSources.read(paramsMap(params));
        String skip = params.optionalText("skipHash");
        if (skip != null && skip.equalsIgnoreCase(MediaSources.md5(bytes))) {
            return null;
        }
        return collection.storeMedia(filename, bytes);
    }

    private static Map<String, Object> paramsMap(Params params) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (String key : List.of("data", "path", "url")) {
            map.put(key, params.raw(key));
        }
        return map;
    }

    private List<Long> guiBrowse(String query) {
        screens.browse(Lookups.query(query));
        return guiFound(query);
    }

    /** The cards a search finds, by the numbers clients know them by. */
    private List<Long> guiFound(String query) {
        return lookups.cardNumbers(collection.searchCards(Lookups.query(query)));
    }

    private long guiAddCards(Object input) {
        Map<?, ?> note = NoteInput.of(input);
        KelmaNoteType type = NoteInput.noteType(collection, note);
        String deck = note.get("deckName") instanceof String name ? name : "";
        Map<String, String> fields = NoteInput.fields(note.get("fields"), type.getFields(), new ArrayList<>());
        Attachments.store(collection, note, type.getFields(), fields);
        screens.add(new KelmaNewNote(deck, type.getId(), fields, NoteInput.tags(note.get("tags"))));
        return 0;
    }

    private static Map<String, Object> orderedMap(String key, Object value, String key2, Object value2) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(key, value);
        map.put(key2, value2);
        return map;
    }
}
