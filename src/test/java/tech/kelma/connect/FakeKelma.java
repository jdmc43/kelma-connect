package tech.kelma.connect;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import tech.kelma.plugin.KelmaAddedNote;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaDeckCounts;
import tech.kelma.plugin.KelmaDeckOptions;
import tech.kelma.plugin.KelmaImported;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaNewNoteType;
import tech.kelma.plugin.KelmaNextReview;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaNoteTypeEdit;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaPreset;
import tech.kelma.plugin.KelmaRenderedCard;
import tech.kelma.plugin.KelmaReview;
import tech.kelma.plugin.KelmaStudyDay;
import tech.kelma.plugin.KelmaTemplate;

/**
 * Kelma Review's collection and screens, in memory, for testing KelmaConnect's actions: what Kelma would hold and
 * do, with its search left to the test ([search]) since Kelma's own search is tested in Kelma Review.
 */
final class FakeKelma implements KelmaCollection {
    final Map<String, KelmaNote> notes = new LinkedHashMap<>();
    final Map<Long, KelmaCardInfo> cards = new LinkedHashMap<>();
    final List<KelmaNoteType> noteTypes = new ArrayList<>();
    final List<String> decks = new ArrayList<>(List.of("Default", "Japanese"));
    final Map<String, byte[]> media = new LinkedHashMap<>();
    final List<String> searches = new ArrayList<>();
    final List<KelmaReview> history = new ArrayList<>();
    long now = 1_700_000_500_000L;
    Function<String, List<String>> search = query -> new ArrayList<>(notes.keySet());
    private long nextCard = 1001;

    static final KelmaNoteType BASIC = new KelmaNoteType(1L, "Basic", false, List.of("Front", "Back"),
            List.of(new KelmaTemplate("Card 1", "{{Front}}", "{{FrontSide}}<hr id=answer>{{Back}}")), ".card {}");

    FakeKelma() {
        noteTypes.add(BASIC);
    }

    KelmaNote note(String guid, String front, String back, List<String> tags) {
        long cardId = nextCard++;
        Map<String, String> ordered = new LinkedHashMap<>();
        ordered.put("Front", front);
        ordered.put("Back", back);
        KelmaNote note = new KelmaNote(guid, BASIC.getId(), ordered, tags, 1_700_000_000_000L, List.of(cardId));
        notes.put(guid, note);
        cards.put(cardId, new KelmaCardInfo(cardId, guid, "Japanese", 0, "review", false, false, 0,
                1_700_000_000_000L + 3 * 86_400_000L, 9, 12.5, 4.2, 6, 1, 1_700_000_100_000L));
        return note;
    }

    @Override
    public List<String> searchNotes(String query) {
        searches.add(query);
        return search.apply(query);
    }

    @Override
    public List<Long> searchCards(String query) {
        List<Long> found = new ArrayList<>();
        for (String guid : searchNotes(query)) {
            found.addAll(notes.get(guid).getCardIds());
        }
        return found;
    }

    @Override
    public List<KelmaNote> notes(List<String> guids) {
        return guids.stream().filter(notes::containsKey).map(notes::get).toList();
    }

    @Override
    public List<KelmaCardInfo> cards(List<Long> ids) {
        return ids.stream().filter(cards::containsKey).map(cards::get).toList();
    }

    @Override
    public List<KelmaDeck> decks() {
        return decks.stream().map(deck -> new KelmaDeck(deck, assigned.get(deck))).toList();
    }

    @Override
    public List<KelmaNoteType> noteTypes() {
        return List.copyOf(noteTypes);
    }

    @Override
    public List<String> mediaNames() {
        return List.copyOf(media.keySet());
    }

    @Override
    public byte[] readMedia(String name) {
        return media.get(name);
    }

    @Override
    public List<KelmaAddedNote> addNotes(List<KelmaNewNote> added) {
        List<KelmaAddedNote> result = new ArrayList<>();
        for (KelmaNewNote note : added) {
            String guid = "added-" + (notes.size() + 1);
            Map<String, String> fields = note.getFields();
            KelmaNote made = note(guid, fields.getOrDefault("Front", ""), fields.getOrDefault("Back", ""),
                    note.getTags());
            result.add(new KelmaAddedNote(guid, made.getCardIds()));
        }
        return result;
    }

    @Override
    public void updateNote(String guid, Map<String, String> fields, List<String> tags) {
        KelmaNote note = notes.get(guid);
        if (note == null) {
            throw new KelmaPluginException(KelmaPluginException.Kind.NotFound, "There's no note " + guid);
        }
        Map<String, String> changed = new LinkedHashMap<>(note.getFields());
        changed.putAll(fields);
        notes.put(guid, new KelmaNote(guid, note.getNoteTypeId(), changed, tags == null ? note.getTags() : tags,
                note.getModifiedAtMillis() + 1000, note.getCardIds()));
    }

    @Override
    public void deleteNotes(List<String> guids) {
        guids.forEach(notes::remove);
    }

    @Override
    public void addTags(List<String> guids, List<String> tags) {
        for (String guid : guids) {
            List<String> now = new ArrayList<>(notes.get(guid).getTags());
            tags.stream().filter(tag -> now.stream().noneMatch(tag::equalsIgnoreCase)).forEach(now::add);
            updateNote(guid, Map.of(), now);
        }
    }

    @Override
    public void removeTags(List<String> guids, List<String> tags) {
        for (String guid : guids) {
            List<String> now = new ArrayList<>(notes.get(guid).getTags());
            now.removeIf(tag -> tags.stream().anyMatch(tag::equalsIgnoreCase));
            updateNote(guid, Map.of(), now);
        }
    }

    @Override
    public void moveCards(List<Long> ids, String deck) {
        for (long id : ids) {
            KelmaCardInfo card = cards.get(id);
            cards.put(id, new KelmaCardInfo(id, card.getNoteGuid(), deck, card.getTemplate(), card.getPhase(),
                    card.getSuspended(), card.getBuried(), card.getFlag(), card.getDueAtMillis(),
                    card.getIntervalDays(), card.getStability(), card.getDifficulty(), card.getReviews(),
                    card.getLapses(), now));
        }
    }

    @Override
    public void setSuspended(List<Long> ids, boolean suspended) {
        ids.forEach(id -> change(id, null, suspended, null, null, null, null));
    }

    @Override
    public void createDeck(String name) {
        if (name.isBlank()) {
            throw new KelmaPluginException(KelmaPluginException.Kind.Invalid, "A deck needs a name");
        }
        decks.add(name);
    }

    @Override
    public KelmaNoteType createNoteType(KelmaNewNoteType made) {
        KelmaNoteType type = new KelmaNoteType(100L + noteTypes.size(), made.getName(), made.getCloze(),
                made.getFields(), made.getTemplates(), made.getCss());
        noteTypes.add(type);
        return type;
    }

    @Override
    public String storeMedia(String name, byte[] bytes) {
        boolean taken = media.containsKey(name) && !java.util.Arrays.equals(media.get(name), bytes);
        String stored = taken ? "2-" + name : name;
        media.put(stored, bytes);
        return stored;
    }

    /** The card with some of its state changed. */
    private void change(long id, String phase, Boolean suspended, Boolean buried, Integer flag, Long due,
            Integer interval) {
        KelmaCardInfo card = cards.get(id);
        cards.put(id, new KelmaCardInfo(id, card.getNoteGuid(), card.getDeck(), card.getTemplate(),
                phase == null ? card.getPhase() : phase, suspended == null ? card.getSuspended() : suspended,
                buried == null ? card.getBuried() : buried, flag == null ? card.getFlag() : flag,
                due == null ? card.getDueAtMillis() : due, interval == null ? card.getIntervalDays() : interval,
                card.getStability(), card.getDifficulty(), card.getReviews(), card.getLapses(), now));
    }

    @Override
    public KelmaRenderedCard render(long cardId) {
        KelmaCardInfo card = cards.get(cardId);
        if (card == null) {
            return null;
        }
        Map<String, String> fields = notes.get(card.getNoteGuid()).getFields();
        return new KelmaRenderedCard(fields.get("Front"), fields.get("Back"), ".card {}");
    }

    @Override
    public List<KelmaNextReview> nextReviews(long cardId) {
        return List.of(new KelmaNextReview(1, now + 60_000, 0), new KelmaNextReview(2, now + 600_000, 0),
                new KelmaNextReview(3, now + 86_400_000, 1), new KelmaNextReview(4, now + 4 * 86_400_000L, 4));
    }

    @Override
    public List<KelmaReview> reviews(List<Long> cardIds) {
        return history.stream().filter(review -> cardIds.contains(review.getCardId())).toList();
    }

    @Override
    public List<KelmaReview> reviewsSince(long afterMillis) {
        return history.stream().filter(review -> review.getId() > afterMillis).toList();
    }

    @Override
    public void answer(long cardId, int answer, long takenMillis) {
        int interval = answer == 1 ? 0 : answer * 2;
        history.add(new KelmaReview(++now, cardId, answer, takenMillis, interval, cards.get(cardId).getIntervalDays(),
                "review"));
        long due = answer == 1 ? now + 600_000 : now + interval * 86_400_000L; // Forgot: a 10-minute step
        change(cardId, answer == 1 ? "relearning" : "review", null, null, null, due, interval);
    }

    @Override
    public void reset(List<Long> ids) {
        ids.forEach(id -> change(id, "new", null, null, null, null, 0));
    }

    @Override
    public void setDueDate(List<Long> ids, int daysFromToday) {
        ids.forEach(id -> change(id, null, null, null, null, now + daysFromToday * 86_400_000L, null));
    }

    @Override
    public void setFlag(List<Long> ids, int flag) {
        ids.forEach(id -> change(id, null, null, null, flag, null, null));
    }

    @Override
    public void setBuried(List<Long> ids, boolean buried) {
        ids.forEach(id -> change(id, null, null, buried, null, null, null));
    }

    @Override
    public void deleteDeck(String name) {
        decks.removeIf(name::equalsIgnoreCase);
    }

    @Override
    public void deleteNoteType(long id) {
        noteTypes.removeIf(type -> type.getId() == id);
    }

    /** What undo() answers next, and how many times it was asked. */
    String undone;
    int undos;

    @Override
    public String undo() {
        undos++;
        String what = undone;
        undone = null;
        return what;
    }

    KelmaStudyDay day = new KelmaStudyDay("2026-08-10", 1_786_330_800_000L, 1_786_417_200_000L);

    @Override
    public KelmaStudyDay studyDay() {
        return day;
    }

    @Override
    public void renameDeck(String from, String to) {
        decks.replaceAll(deck -> deck.equals(from) || deck.startsWith(from + "::") ? to + deck.substring(from.length())
                : deck);
        cards.values().stream().filter(card -> card.getDeck().equals(from)).map(KelmaCardInfo::getId).toList()
                .forEach(id -> moveCards(List.of(id), to));
    }

    // Deck options: a deck uses a preset (by id) or has options of its own.
    static final KelmaDeckOptions DEFAULTS = new KelmaDeckOptions(20, 200, List.of(1, 10), List.of(10), 0.9, 36_500, 60,
            true, true, true, false, true);
    final Map<String, KelmaPreset> presets = new LinkedHashMap<>();
    final Map<String, String> assigned = new LinkedHashMap<>();
    final Map<String, KelmaDeckOptions> ownOptions = new LinkedHashMap<>();
    final Map<String, Integer> reviewedDays = new LinkedHashMap<>();
    private int nextPreset = 0;

    @Override
    public List<KelmaDeckCounts> deckCounts(List<String> names) {
        return names.stream().filter(decks::contains).map(deck -> new KelmaDeckCounts(deck, count(deck, "new"),
                count(deck, "learning"), count(deck, "review"), count(deck, null))).toList();
    }

    /** The cards in [deck], in [phase] or any. */
    private int count(String deck, String phase) {
        return (int) cards.values().stream()
                .filter(card -> card.getDeck().equals(deck) && (phase == null || phase.equals(card.getPhase())))
                .count();
    }

    @Override
    public List<Long> queue(String deck) {
        return cards.values().stream().filter(card -> card.getDeck().equals(deck)).map(KelmaCardInfo::getId).toList();
    }

    @Override
    public KelmaDeckOptions deckOptions(String deck) {
        String preset = assigned.get(deck);
        return preset != null ? presets.get(preset).getOptions() : ownOptions.getOrDefault(deck, DEFAULTS);
    }

    @Override
    public List<KelmaPreset> presets() {
        return presets.values().stream().map(preset -> new KelmaPreset(preset.getId(), preset.getName(),
                preset.getOptions(), assigned.entrySet().stream().filter(e -> e.getValue().equals(preset.getId()))
                        .map(Map.Entry::getKey).toList())).toList();
    }

    @Override
    public int reviewedToday() {
        return reviewedDays.getOrDefault("2026-08-10", 0);
    }

    @Override
    public Map<String, Integer> reviewedByDay() {
        return reviewedDays;
    }

    @Override
    public void saveDeckOptions(String deck, KelmaDeckOptions options) {
        String preset = assigned.get(deck);
        if (preset != null) {
            updatePreset(preset, options);
        } else {
            ownOptions.put(deck, options);
        }
    }

    @Override
    public KelmaPreset createPreset(String name, KelmaDeckOptions options) {
        if (presets.values().stream().anyMatch(preset -> preset.getName().equalsIgnoreCase(name))) {
            throw new KelmaPluginException(KelmaPluginException.Kind.Invalid, "A preset with this name already exists");
        }
        KelmaPreset made = new KelmaPreset("preset-" + ++nextPreset, name, options == null ? DEFAULTS : options,
                List.of());
        presets.put(made.getId(), made);
        return made;
    }

    @Override
    public KelmaPreset clonePreset(String id, String name) {
        return createPreset(name, preset(id).getOptions());
    }

    @Override
    public void updatePreset(String id, KelmaDeckOptions options) {
        KelmaPreset preset = preset(id);
        presets.put(id, new KelmaPreset(id, preset.getName(), options, List.of()));
    }

    @Override
    public void renamePreset(String id, String name) {
        KelmaPreset preset = preset(id);
        presets.put(id, new KelmaPreset(id, name, preset.getOptions(), List.of()));
    }

    @Override
    public void deletePreset(String id) {
        KelmaPreset preset = preset(id);
        assigned.entrySet().removeIf(entry -> {
            if (!entry.getValue().equals(id)) {
                return false;
            }
            ownOptions.put(entry.getKey(), preset.getOptions());
            return true;
        });
        presets.remove(id);
    }

    @Override
    public void assignPreset(String deck, String id) {
        if (id == null) {
            assigned.remove(deck);
        } else {
            preset(id);
            assigned.put(deck, id);
        }
    }

    private KelmaPreset preset(String id) {
        KelmaPreset preset = presets.get(id);
        if (preset == null) {
            throw new KelmaPluginException(KelmaPluginException.Kind.NotFound, "There's no preset " + id);
        }
        return preset;
    }

    /** The note type with the editor's operations, without its checks beyond names. */
    @Override
    public KelmaNoteType editNoteType(long id, List<KelmaNoteTypeEdit> edits) {
        KelmaNoteType type = noteTypes.stream().filter(t -> t.getId() == id).findFirst().orElseThrow();
        String name = type.getName();
        String css = type.getCss();
        List<String> fields = new ArrayList<>(type.getFields());
        List<KelmaTemplate> templates = new ArrayList<>(type.getTemplates());
        for (KelmaNoteTypeEdit edit : edits) {
            if (edit instanceof KelmaNoteTypeEdit.Rename rename) {
                name = rename.getName();
            } else if (edit instanceof KelmaNoteTypeEdit.SetCss set) {
                css = set.getCss();
            } else if (edit instanceof KelmaNoteTypeEdit.SetTemplate set) {
                templates.set(set.getIndex(), new KelmaTemplate(set.getName(), set.getFront(), set.getBack()));
            } else if (edit instanceof KelmaNoteTypeEdit.AddField add) {
                fields.add(add.getPosition() == null ? fields.size() : add.getPosition(), add.getName());
            } else if (edit instanceof KelmaNoteTypeEdit.RenameField rename) {
                fields.set(field(fields, rename.getFrom()), rename.getTo());
            } else if (edit instanceof KelmaNoteTypeEdit.MoveField move) {
                fields.add(move.getPosition(), fields.remove(field(fields, move.getName())));
            } else if (edit instanceof KelmaNoteTypeEdit.DeleteField delete) {
                fields.remove(field(fields, delete.getName()));
            } else if (edit instanceof KelmaNoteTypeEdit.AddTemplate add) {
                templates.add(new KelmaTemplate(add.getName(), add.getFront(), add.getBack()));
            } else if (edit instanceof KelmaNoteTypeEdit.DeleteTemplate delete) {
                templates.remove(delete.getIndex());
            }
        }
        KelmaNoteType edited = new KelmaNoteType(id, name, type.getCloze(), fields, templates, css);
        noteTypes.set(noteTypes.indexOf(type), edited);
        return edited;
    }

    private static int field(List<String> fields, String name) {
        int index = fields.indexOf(name);
        if (index < 0) {
            throw new KelmaPluginException(KelmaPluginException.Kind.NotFound, "The note type has no field " + name);
        }
        return index;
    }

    final List<String> imported = new ArrayList<>();

    @Override
    public byte[] exportPackage(String deck, boolean withScheduling, boolean withMedia) {
        return ("apkg " + deck + (withScheduling ? " with scheduling" : "")).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void deleteMedia(String name) {
        if (name.startsWith("synced")) {
            throw new KelmaPluginException(KelmaPluginException.Kind.Invalid, name + " has synced");
        }
        media.remove(name);
    }

    @Override
    public KelmaImported importFile(String filename, byte[] bytes) {
        imported.add(filename + ": " + new String(bytes, StandardCharsets.UTF_8));
        return new KelmaImported(1, 1, 0, 0, List.of());
    }

    // Words, as Kelma Review keeps them: marks and links recorded here; a link's note's cards come with it.
    final List<tech.kelma.plugin.KelmaWordOperation> wordOperations = new ArrayList<>();

    @Override
    public List<String> wordLanguages() {
        return wordOperations.stream().map(tech.kelma.plugin.KelmaWordOperation::getLanguage).distinct().toList();
    }

    @Override
    public tech.kelma.plugin.KelmaWords words(String language) {
        List<tech.kelma.plugin.KelmaWordMark> marks = new ArrayList<>();
        List<tech.kelma.plugin.KelmaWordLink> links = new ArrayList<>();
        List<tech.kelma.plugin.KelmaWordCard> linkedCards = new ArrayList<>();
        for (tech.kelma.plugin.KelmaWordOperation op : wordOperations) {
            if (!op.getLanguage().equals(language)) continue;
            if (op.getOp().equals("mark")) marks.add(new tech.kelma.plugin.KelmaWordMark(op.getLemma(), op.getState(), op.getAtMillis()));
            if (op.getOp().equals("link")) {
                links.add(new tech.kelma.plugin.KelmaWordLink(op.getLemma(), op.getNoteGuid(), op.getHow(), op.getAtMillis()));
                for (KelmaCardInfo card : cards.values()) {
                    if (card.getNoteGuid().equals(op.getNoteGuid())) {
                        linkedCards.add(new tech.kelma.plugin.KelmaWordCard(card.getNoteGuid(), card.getId(), card.getTemplate(), card.getPhase(), 3L, card.getSuspended(), 0L));
                    }
                }
            }
        }
        return new tech.kelma.plugin.KelmaWords(language, marks, links, List.of(), List.of(), List.of(), linkedCards);
    }

    @Override
    public List<tech.kelma.plugin.KelmaWordResult> wordOperations(List<tech.kelma.plugin.KelmaWordOperation> operations) {
        List<tech.kelma.plugin.KelmaWordResult> results = new ArrayList<>();
        for (tech.kelma.plugin.KelmaWordOperation op : operations) {
            boolean known = List.of("mark", "unmark", "link", "unlink", "setMeaning").contains(op.getOp());
            if (known) wordOperations.add(op);
            results.add(new tech.kelma.plugin.KelmaWordResult(op.getId(), known, known ? "" : "unknown op " + op.getOp()));
        }
        return results;
    }
}
