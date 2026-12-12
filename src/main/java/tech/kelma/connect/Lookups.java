package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaPluginException;

/**
 * What every action needs from Kelma's collection: clients' numbers turned into Kelma's notes and cards and back
 * ({@link Ids}), notes and cards by id, and note types by id or name.
 */
final class Lookups {
    final KelmaCollection collection;
    final Ids ids;

    Lookups(KelmaCollection collection, Ids ids) {
        this.collection = collection;
        this.ids = ids;
    }

    /** Runs an action, giving Kelma's refusal as the action's error. */
    static Object kelma(Supplier<Object> action) {
        try {
            return action.get();
        } catch (KelmaPluginException refused) {
            throw new ActionError(refused.getMessage());
        }
    }

    static String query(String query) {
        return query == null ? "" : query;
    }

    /** The notes with these numbers, in order; null for a number that names no note. */
    List<String> guids(List<Long> noteIds) {
        List<String> guids = new ArrayList<>();
        for (long id : noteIds) {
            guids.add(ids.noteGuid(id, () -> collection.searchNotes("")));
        }
        return guids;
    }

    /** The guids of notes that exist among these numbers, in order. */
    List<String> existingGuids(List<Long> noteIds) {
        return guids(noteIds).stream().filter(Objects::nonNull).toList();
    }

    /** The cards a Browse search finds, in Browse's order, by the numbers clients know them by. */
    List<Long> foundCards(String query) {
        return cardNumbers(collection.searchCards(query(query)));
    }

    long noteNumber(String guid) {
        return ids.note(guid);
    }

    List<Long> cardNumbers(List<Long> cardIds) {
        return cardIds.stream().map(ids::card).toList();
    }

    /** The cards clients' numbers mean, in order. */
    List<Long> cardIds(List<Long> numbers) {
        return numbers.stream().map(number -> ids.cardId(number, () -> collection.searchCards(""))).toList();
    }

    Map<String, KelmaNote> notesByGuid(List<String> guids) {
        List<String> known = guids.stream().filter(Objects::nonNull).distinct().toList();
        return collection.notes(known).stream().collect(Collectors.toMap(KelmaNote::getGuid, Function.identity()));
    }

    /** The cards for clients' numbers, keyed by those numbers (missing ones left out). */
    Map<Long, KelmaCardInfo> cardsByNumber(List<Long> numbers) {
        List<Long> cardIds = cardIds(numbers);
        Map<Long, KelmaCardInfo> byId = collection.cards(cardIds.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(KelmaCardInfo::getId, Function.identity()));
        Map<Long, KelmaCardInfo> byNumber = new LinkedHashMap<>();
        for (int i = 0; i < numbers.size(); i++) {
            KelmaCardInfo card = byId.get(cardIds.get(i));
            if (card != null) {
                byNumber.put(numbers.get(i), card);
            }
        }
        return byNumber;
    }

    Map<Long, String> modelNames() {
        return collection.noteTypes().stream().collect(Collectors.toMap(KelmaNoteType::getId, KelmaNoteType::getName));
    }

    KelmaNoteType modelById(long id) {
        return collection.noteTypes().stream().filter(type -> type.getId() == id).findFirst()
                .orElseThrow(() -> new ActionError("model was not found: " + id));
    }

    /** The note type a {@code modelName} parameter names. */
    KelmaNoteType modelNamed(Object name) {
        if (!(name instanceof String text) || text.isEmpty()) {
            throw new ActionError("model was not found: " + name);
        }
        return NoteInput.noteType(collection, text);
    }

    /** Every note in the collection. */
    List<KelmaNote> allNotes() {
        return collection.notes(collection.searchNotes(""));
    }
}
