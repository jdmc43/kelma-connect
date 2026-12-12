package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import tech.kelma.plugin.KelmaNote;

/** Anki-Connect's note actions beyond adding one: adding many, checking, updating, tags and deleting. */
final class NoteActions {
    private final Lookups lookups;

    NoteActions(Lookups lookups) {
        this.lookups = lookups;
    }

    void registerInto(LegacyApi api) {
        api.register("canAddNote", (params, call) -> Lookups.kelma(() -> canAdd(params.raw("note")) == null));
        api.register("canAddNoteWithErrorDetail", (params, call) ->
                Lookups.kelma(() -> detail(canAdd(params.raw("note")))));
        api.register("canAddNotes", (params, call) -> Lookups.kelma(() ->
                NoteChecks.errors(lookups, params.list("notes")).stream().map(error -> error == null).toList()));
        api.register("canAddNotesWithErrorDetail", (params, call) -> Lookups.kelma(() ->
                NoteChecks.errors(lookups, params.list("notes")).stream().map(NoteActions::detail).toList()));
        api.register("addNotes", (params, call) -> Lookups.kelma(() -> addNotes(params.list("notes"))));
        api.register("updateNote", (params, call) -> Lookups.kelma(() -> updateNote(NoteInput.of(params.raw("note")))));
        api.register("updateNoteTags", (params, call) -> Lookups.kelma(() ->
                setTags(note(params.raw("note")), NoteInput.tags(params.raw("tags")))));
        api.register("getNoteTags", (params, call) -> Lookups.kelma(() -> note(params.raw("note")).getTags()));
        api.register("removeTags", (params, call) -> Lookups.kelma(() -> {
            List<String> guids = lookups.existingGuids(params.ids("notes"));
            lookups.collection.removeTags(guids, NoteInput.tags(params.raw("tags")));
            return null;
        }));
        api.register("getTags", (params, call) -> Lookups.kelma(this::allTags));
        api.register("replaceTags", (params, call) -> Lookups.kelma(() -> replaceTags(
                lookups.collection.notes(lookups.existingGuids(params.ids("notes"))),
                params.text("tag_to_replace"), params.text("replace_with_tag"))));
        api.register("replaceTagsInAllNotes", (params, call) -> Lookups.kelma(() -> replaceTags(lookups.allNotes(),
                params.text("tag_to_replace"), params.text("replace_with_tag"))));
        api.register("deleteNotes", (params, call) -> Lookups.kelma(() -> {
            lookups.collection.deleteNotes(lookups.existingGuids(params.ids("notes")));
            return null;
        }));
        api.register("cardsToNotes", (params, call) -> Lookups.kelma(() -> cardsToNotes(params.ids("cards"))));
    }

    /** Why a note can't be added, or null when it can. */
    private String canAdd(Object note) {
        try {
            NoteChecks.check(lookups, note);
            return null;
        } catch (ActionError refused) {
            return refused.getMessage();
        }
    }

    private static Map<String, Object> detail(String error) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("canAdd", error == null);
        if (error != null) {
            detail.put("error", error);
        }
        return detail;
    }

    /** All or nothing: any note that can't be added fails the batch with every note's error, in order. */
    private List<Long> addNotes(List<Object> notes) {
        List<String> errors = NoteChecks.errors(lookups, notes);
        if (errors.stream().anyMatch(java.util.Objects::nonNull)) {
            throw new ActionError(NoteChecks.pythonList(errors));
        }
        List<Long> added = new ArrayList<>();
        for (Object note : notes) {
            added.add(NoteChecks.add(lookups, NoteChecks.check(lookups, note)));
        }
        return added;
    }

    /** The note a {@code note} parameter (its number) names. */
    private KelmaNote note(Object number) {
        String guid = lookups.guids(List.of(Params.integer(number, "note"))).get(0);
        List<KelmaNote> found = guid == null ? List.of() : lookups.collection.notes(List.of(guid));
        if (found.isEmpty()) {
            throw new ActionError("Note was not found: " + number);
        }
        return found.get(0);
    }

    /** Fields (and their media) and tags; tags are checked first, so a bad list changes nothing. */
    private Object updateNote(Map<?, ?> input) {
        KelmaNote note = note(input.get("id"));
        List<String> tags = input.containsKey("tags") ? NoteInput.tags(input.get("tags")) : null;
        List<String> names = new ArrayList<>(note.getFields().keySet());
        Map<String, String> fields = NoteInput.fields(input.get("fields"), names, new ArrayList<>());
        Map<String, String> withMedia = new LinkedHashMap<>(note.getFields());
        withMedia.putAll(fields);
        Attachments.store(lookups.collection, input, names, withMedia);
        names.forEach(name -> {
            if (!withMedia.get(name).equals(note.getFields().get(name))) {
                fields.put(name, withMedia.get(name));
            }
        });
        lookups.collection.updateNote(note.getGuid(), fields, tags);
        return null;
    }

    private Object setTags(KelmaNote note, List<String> tags) {
        lookups.collection.updateNote(note.getGuid(), Map.of(), tags);
        return null;
    }

    /** Every tag in the collection, sorted, each once whatever its case. */
    private List<String> allTags() {
        Map<String, String> tags = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (KelmaNote note : lookups.allNotes()) {
            note.getTags().forEach(tag -> tags.putIfAbsent(tag, tag));
        }
        return new ArrayList<>(tags.values());
    }

    private Object replaceTags(List<KelmaNote> notes, String from, String to) {
        for (KelmaNote note : notes) {
            if (note.getTags().stream().noneMatch(from::equalsIgnoreCase)) {
                continue;
            }
            Set<String> tags = new LinkedHashSet<>();
            for (String tag : note.getTags()) {
                tags.add(tag.equalsIgnoreCase(from) ? to : tag);
            }
            lookups.collection.updateNote(note.getGuid(), Map.of(), List.copyOf(tags));
        }
        return null;
    }

    /** The cards' notes, each once, in the order of their first card. */
    private List<Long> cardsToNotes(List<Long> cards) {
        Set<Long> notes = new LinkedHashSet<>();
        lookups.cardsByNumber(cards).values().forEach(card -> notes.add(lookups.noteNumber(card.getNoteGuid())));
        return new ArrayList<>(notes);
    }
}
