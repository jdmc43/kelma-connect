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

    List<KelmaNoteType> noteTypes();

    List<String> mediaNames();

    byte[] readMedia(String name);

    List<KelmaAddedNote> addNotes(List<KelmaNewNote> notes);

    void updateNote(String guid, Map<String, String> fields, List<String> tags);

    void deleteNotes(List<String> guids);

    void addTags(List<String> guids, List<String> tags);

    void removeTags(List<String> guids, List<String> tags);

    void moveCards(List<Long> ids, String deck);

    void setSuspended(List<Long> ids, boolean suspended);

    void createDeck(String name);

    KelmaNoteType createNoteType(KelmaNewNoteType noteType);

    String storeMedia(String name, byte[] bytes);
}
