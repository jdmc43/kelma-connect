package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import tech.kelma.plugin.KelmaAddedNote;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaNewNote;
import tech.kelma.plugin.KelmaNewNoteType;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaNextReview;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaRenderedCard;
import tech.kelma.plugin.KelmaReview;
import tech.kelma.plugin.KelmaScreens;
import tech.kelma.plugin.KelmaTemplate;

/**
 * Kelma Review's collection and screens, in memory, for testing KelmaConnect's actions: what Kelma would hold and
 * do, with its search left to the test ([search]) since Kelma's own search is tested in Kelma Review.
 */
final class FakeKelma implements KelmaCollection, KelmaScreens {
    final Map<String, KelmaNote> notes = new LinkedHashMap<>();
    final Map<Long, KelmaCardInfo> cards = new LinkedHashMap<>();
    final List<KelmaNoteType> noteTypes = new ArrayList<>();
    final List<String> decks = new ArrayList<>(List.of("Default", "Japanese"));
    final Map<String, byte[]> media = new LinkedHashMap<>();
    final List<String> searches = new ArrayList<>();
    final List<String> browsed = new ArrayList<>();
    final List<KelmaNewNote> addScreens = new ArrayList<>();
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
        return decks.stream().map(KelmaDeck::new).toList();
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

    @Override
    public void browse(String query) {
        browsed.add(query);
    }

    @Override
    public void add(KelmaNewNote note) {
        addScreens.add(note);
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
        change(cardId, answer == 1 ? "relearning" : "review", null, null, null, now + interval * 86_400_000L, interval);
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
}
