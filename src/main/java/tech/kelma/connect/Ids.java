package tech.kelma.connect;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Numbers for Kelma's notes and decks. Anki-Connect clients keep numeric ids, while Kelma names a note by its guid
 * and a deck by its name; each gets a number derived from it (53 bits, which every JSON client reads exactly), the
 * same on every device and after a reinstall. Cards and note types keep Kelma's own numbers, except a card made on
 * this device, whose id is a 64-bit number a JavaScript client can't hold exactly: it gets a 53-bit number too.
 */
final class Ids {
    private static final long MASK = (1L << 53) - 1;

    private final Map<Long, String> notes = new ConcurrentHashMap<>();
    private final Map<Long, Long> cards = new ConcurrentHashMap<>();

    /** The number of a note guid or a deck name. */
    static long of(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            long value = 0;
            for (int i = 0; i < 8; i++) {
                value = (value << 8) | (digest[i] & 0xff);
            }
            long id = value & MASK;
            return id == 0 ? 1 : id;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Java has no SHA-256", e);
        }
    }

    /** A note type's number for API v1, which needs a positive one: its id, or one derived from a built-in's. */
    static long noteType(long kelmaId) {
        return kelmaId > 0 && kelmaId <= MASK ? kelmaId : of("notetype:" + kelmaId);
    }

    long note(String guid) {
        long id = of(guid);
        notes.put(id, guid);
        return id;
    }

    /** A card's number for clients: its id when a client can hold it exactly, else one derived from it. */
    long card(long kelmaId) {
        if (kelmaId > 0 && kelmaId <= MASK) {
            return kelmaId;
        }
        long number = of("card:" + kelmaId);
        cards.put(number, kelmaId);
        return number;
    }

    /** The card a client's number means: one given out before, or found among [allCards]; else the number itself. */
    long cardId(long number, Supplier<List<Long>> allCards) {
        Long id = cards.get(number);
        if (id == null && number > 0) {
            allCards.get().forEach(this::card);
            id = cards.get(number);
        }
        return id == null ? number : id;
    }

    /** The note with this number: one seen before, or found among [allGuids]; null when there is none. */
    String noteGuid(long id, Supplier<List<String>> allGuids) {
        String guid = notes.get(id);
        if (guid == null) {
            allGuids.get().forEach(this::note);
            guid = notes.get(id);
        }
        return guid;
    }
}
