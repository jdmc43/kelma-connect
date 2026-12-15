package tech.kelma.plugin;

import java.util.List;
import java.util.Map;

/** The learner's collection (Kelma Review's KelmaCollection). Calls block; never call from Kelma's UI thread. */
public interface KelmaCollection {
    List<String> searchNotes(String query);

    List<Long> searchCards(String query);

    List<KelmaNote> notes(List<String> guids);

    List<KelmaCardInfo> cards(List<Long> ids);

    List<KelmaDeck> decks();

    List<KelmaDeckCounts> deckCounts(List<String> decks);

    List<Long> queue(String deck);

    KelmaDeckOptions deckOptions(String deck);

    List<KelmaPreset> presets();

    int reviewedToday();

    /** Kelma Review 1.0.34 and later. */
    KelmaStudyDay studyDay();

    Map<String, Integer> reviewedByDay();

    List<KelmaNoteType> noteTypes();

    List<String> mediaNames();

    byte[] readMedia(String name);

    byte[] exportPackage(String deck, boolean withScheduling, boolean withMedia);

    KelmaRenderedCard render(long cardId);

    List<KelmaNextReview> nextReviews(long cardId);

    List<KelmaReview> reviews(List<Long> cardIds);

    List<KelmaReview> reviewsSince(long afterMillis);

    List<KelmaAddedNote> addNotes(List<KelmaNewNote> notes);

    void updateNote(String guid, Map<String, String> fields, List<String> tags);

    void deleteNotes(List<String> guids);

    void addTags(List<String> guids, List<String> tags);

    void removeTags(List<String> guids, List<String> tags);

    void moveCards(List<Long> ids, String deck);

    void setSuspended(List<Long> ids, boolean suspended);

    void answer(long cardId, int answer, long takenMillis);

    void reset(List<Long> ids);

    void setDueDate(List<Long> ids, int daysFromToday);

    void setFlag(List<Long> ids, int flag);

    void setBuried(List<Long> ids, boolean buried);

    void createDeck(String name);

    void deleteDeck(String name);

    /** Kelma Review 1.0.34 and later. */
    void renameDeck(String from, String to);

    void saveDeckOptions(String deck, KelmaDeckOptions options);

    KelmaPreset createPreset(String name, KelmaDeckOptions options);

    KelmaPreset clonePreset(String id, String name);

    void updatePreset(String id, KelmaDeckOptions options);

    void renamePreset(String id, String name);

    void deletePreset(String id);

    void assignPreset(String deck, String id);

    KelmaNoteType createNoteType(KelmaNewNoteType noteType);

    KelmaNoteType editNoteType(long id, List<KelmaNoteTypeEdit> edits);

    /** Kelma Review 1.0.34 and later. */
    void deleteNoteType(long id);

    /** Kelma Review 1.0.34 and later: what it undid, or null. */
    String undo();

    String storeMedia(String name, byte[] bytes);

    void deleteMedia(String name);

    KelmaImported importFile(String filename, byte[] bytes);

    /** The languages the learner has words in (lexicon codes). Kelma Review 1.0.35 and later. */
    java.util.List<String> wordLanguages();

    /** A language's words, as Words keeps them. Kelma Review 1.0.35 and later. */
    KelmaWords words(String language);

    /** Records word operations (sent to KelmaSync at the next sync). Kelma Review 1.0.35 and later. */
    java.util.List<KelmaWordResult> wordOperations(java.util.List<KelmaWordOperation> operations);
}
