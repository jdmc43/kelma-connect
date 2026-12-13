package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import tech.kelma.plugin.KelmaAddedNote;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaPluginException;

/** API v1's notes and tags. A tag exists while a note has it, so the tag list is every note's tags. */
final class V1Notes {
    private final V1Context context;
    private final V1NoteDrafts drafts;

    V1Notes(V1Context context) {
        this.context = context;
        this.drafts = new V1NoteDrafts(context);
    }

    void registerInto(V1Api api) {
        V1Notes self = this;
        api.read("notes.get", params -> self.record(context.note(params.entityId("id")))).takes("id!");
        api.read("notes.getMany", self::getMany).takes("ids!");
        api.read("notes.search", self::search).takes("query!", "limit", "cursor", "sort");
        api.read("notes.validate", params -> {
            V1Params note = V1Params.nested(params.raw("note"), "note", V1NoteDrafts.NOTE_INPUT);
            return self.drafts.check(self.drafts.draft(note, "note"), List.of()).validation(context.ids);
        }).takes("note!");
        api.read("notes.validateMany", self::validateMany).takes("notes!");
        api.write("notes.create", params -> self.create(self.drafts.draft(params, "")))
                .takes("noteType!", "deck!", "fields!", "tags", "duplicates", "rejectEmptyQuestions");
        api.write("notes.createMany", self::createMany).takes("notes!", "atomic");
        api.write("notes.update", self::update).takes("id!", "patch!");
        api.write("notes.delete", self::delete).takes("ids!");
        api.read("tags.list", params -> self.tags());
        api.write("tags.add", params -> self.changeTags(params, true)).takes("noteIds!", "tags!");
        api.write("tags.remove", params -> self.changeTags(params, false)).takes("noteIds!", "tags!");
        api.write("tags.replace", self::replaceTag).takes("from!", "to!", "noteIds", "allNotes");
    }

    private Map<String, Object> record(KelmaNote note) {
        return V1Records.note(context.ids, note, context.noteTypeName(note.getNoteTypeId()));
    }

    private Map<String, Object> getMany(V1Params params) {
        List<Long> ids = params.entityIds("ids");
        Map<Long, KelmaNote> notes = context.notes(ids);
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            long id = ids.get(i);
            items.add(V1Context.item(i, () -> {
                KelmaNote note = notes.get(id);
                if (note == null) {
                    throw V1Error.notFound("No note " + id + ".").with("id", String.valueOf(id));
                }
                return record(note);
            }));
        }
        return V1Context.items(items);
    }

    private Map<String, Object> search(V1Params params) {
        String query = params.optionalText("query");
        if (query == null) {
            throw V1Params.missing("query", "a string");
        }
        int limit = (int) params.integer("limit", 100, 1, 1000);
        String cursor = params.has("cursor") ? params.text("cursor") : null;
        V1Sort sort = V1Sort.of(params, V1Sort.NOTE_COLUMNS);
        String key = "notes.search " + context.session() + " " + query + " " + sort + " " + limit;
        Cursors.Page page = context.cursors.page(key, cursor, limit, () -> {
            List<String> guids = searchNotes(query);
            if (sort == null) {
                return guids.stream().map(context.ids::note).sorted().toList();
            }
            List<KelmaNote> notes = new ArrayList<>(context.collection.notes(guids));
            notes.sort(sort.notes(context));
            return notes.stream().map(note -> context.ids.note(note.getGuid())).toList();
        });
        List<Long> ids = page.continued() ? new ArrayList<>(context.notes(page.ids()).keySet()) : page.ids();
        return Cursors.idPage(ids, page.nextCursor());
    }

    private List<String> searchNotes(String query) {
        try {
            return context.collection.searchNotes(query);
        } catch (KelmaPluginException refused) {
            throw V1Error.invalidSearch(refused.getMessage());
        }
    }

    private Map<String, Object> validateMany(V1Params params) {
        List<Object> notes = params.list("notes");
        List<V1NoteDrafts.Draft> parsed = new ArrayList<>();
        for (int i = 0; i < notes.size(); i++) {
            parsed.add(drafts.draft(V1Params.nested(notes.get(i), "notes/" + i, V1NoteDrafts.NOTE_INPUT),
                    "notes/" + i));
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < parsed.size(); i++) {
            V1NoteDrafts.Draft draft = parsed.get(i);
            items.add(V1Context.item(i, () -> drafts.check(draft, List.of()).validation(context.ids)));
        }
        return V1Context.items(items);
    }

    private Map<String, Object> create(V1NoteDrafts.Draft draft) {
        V1NoteDrafts.Checked checked = drafts.check(draft, List.of());
        if (!checked.valid()) {
            throw V1NoteDrafts.invalid(checked);
        }
        return created(context.collection.addNotes(List.of(newNote(draft))).get(0));
    }

    private static KelmaNewNote newNote(V1NoteDrafts.Draft draft) {
        return new KelmaNewNote(draft.deck().getName(), draft.type().getId(), V1NoteDrafts.allFields(draft),
                draft.tags());
    }

    private Map<String, Object> created(KelmaAddedNote added) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("noteId", String.valueOf(context.ids.note(added.getGuid())));
        result.put("cardIds", V1Context.idStrings(context.lookups.cardNumbers(added.getCardIds())));
        return result;
    }

    /** Each note on its own; or, atomic, all checked (repeats within the batch too) and added together, or none. */
    private Map<String, Object> createMany(V1Params params) {
        List<Object> notes = params.list("notes");
        List<V1NoteDrafts.Draft> parsed = new ArrayList<>();
        for (int i = 0; i < notes.size(); i++) {
            parsed.add(drafts.draft(V1Params.nested(notes.get(i), "notes/" + i, V1NoteDrafts.NOTE_INPUT),
                    "notes/" + i));
        }
        List<Map<String, Object>> items = new ArrayList<>();
        if (!params.bool("atomic", false)) {
            for (int i = 0; i < parsed.size(); i++) {
                V1NoteDrafts.Draft draft = parsed.get(i);
                items.add(V1Context.item(i, () -> create(draft)));
            }
            return V1Context.items(items);
        }
        List<Map<String, Object>> problems = new ArrayList<>();
        for (int i = 0; i < parsed.size(); i++) {
            V1NoteDrafts.Checked checked = drafts.check(parsed.get(i), parsed.subList(0, i));
            if (!checked.valid()) {
                problems.add(V1Records.object("index", i, "issues", checked.issues()));
            }
        }
        if (!problems.isEmpty()) {
            throw V1Error.validationFailed("Some notes can't be added; none were.").with("items", problems);
        }
        if (parsed.isEmpty()) {
            return V1Context.items(items);
        }
        List<KelmaAddedNote> added = context.collection.addNotes(parsed.stream().map(V1Notes::newNote).toList());
        for (int i = 0; i < added.size(); i++) {
            items.add(V1Records.object("index", i, "result", created(added.get(i))));
        }
        return V1Context.items(items);
    }

    /** Fields merge by name; tags, when given, replace the note's. */
    private Map<String, Object> update(V1Params params) {
        KelmaNote note = context.note(params.entityId("id"));
        V1Params patch = V1Params.nested(params.raw("patch"), "patch", "fields", "tags");
        if (patch.asMap().isEmpty()) {
            throw V1Error.invalidParams("The patch is empty.").with("pointer", "/patch");
        }
        Map<String, String> fields = patch.has("fields") ? V1Params.fieldValues(patch.raw("fields"), "patch/fields")
                : Map.of();
        for (String name : fields.keySet()) {
            if (!note.getFields().containsKey(name)) {
                throw V1Error.validationFailed("The note has no field named " + name + ".").with("field", name);
            }
        }
        List<String> tags = patch.has("tags") ? V1NoteDrafts.strings(patch.raw("tags"), "patch/tags") : null;
        context.collection.updateNote(note.getGuid(), fields, tags);
        return record(context.note(params.entityId("id")));
    }

    private Map<String, Object> delete(V1Params params) {
        List<Long> ids = params.entityIds("ids");
        Map<Long, KelmaNote> notes = context.notes(ids);
        return V1Context.each(ids, id -> {
            KelmaNote note = found(notes, id);
            context.collection.deleteNotes(List.of(note.getGuid()));
            return V1Context.ack(true);
        });
    }

    private static KelmaNote found(Map<Long, KelmaNote> notes, long id) {
        KelmaNote note = notes.get(id);
        if (note == null) {
            throw V1Error.notFound("No note " + id + ".").with("id", String.valueOf(id));
        }
        return note;
    }

    /** Every tag, sorted, each once whatever its case. */
    private List<String> tags() {
        Map<String, String> tags = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        context.lookups.allNotes().forEach(note -> note.getTags().forEach(tag -> tags.putIfAbsent(tag, tag)));
        return new ArrayList<>(tags.values());
    }

    private Map<String, Object> changeTags(V1Params params, boolean add) {
        List<Long> ids = params.entityIds("noteIds");
        List<String> tags = params.strings("tags");
        Map<Long, KelmaNote> notes = context.notes(ids);
        return V1Context.each(ids, id -> {
            KelmaNote note = found(notes, id);
            boolean changed = tags.stream().anyMatch(tag ->
                    note.getTags().stream().anyMatch(tag::equalsIgnoreCase) != add);
            if (changed && add) {
                context.collection.addTags(List.of(note.getGuid()), tags);
            } else if (changed) {
                context.collection.removeTags(List.of(note.getGuid()), tags);
            }
            return V1Context.ack(changed);
        });
    }

    /** Renames a tag (whatever its case), and the tags under it ({@code from::…}), on the notes chosen. */
    private Map<String, Object> replaceTag(V1Params params) {
        String from = params.text("from");
        String to = params.text("to");
        boolean all = params.bool("allNotes", false);
        if (params.has("noteIds") == params.has("allNotes") || (params.has("allNotes") && !all)) {
            throw V1Error.invalidParams("Give noteIds, or allNotes: true.").with("pointer", "/noteIds");
        }
        List<KelmaNote> notes = all ? context.lookups.allNotes()
                : new ArrayList<>(context.notes(params.entityIds("noteIds")).values());
        int changed = 0;
        Set<String> done = new LinkedHashSet<>();
        for (KelmaNote note : notes) {
            if (!done.add(note.getGuid())) {
                continue;
            }
            Set<String> tags = new LinkedHashSet<>();
            boolean renamed = false;
            for (String tag : note.getTags()) {
                String lower = tag.toLowerCase();
                String prefix = from.toLowerCase();
                if (lower.equals(prefix) || lower.startsWith(prefix + "::")) {
                    tags.add(to + tag.substring(from.length()));
                    renamed = true;
                } else {
                    tags.add(tag);
                }
            }
            if (renamed) {
                context.collection.updateNote(note.getGuid(), Map.of(), List.copyOf(tags));
                changed++;
            }
        }
        return Map.of("changedCount", changed);
    }

}
