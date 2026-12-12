package tech.kelma.connect;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCardInfo;

/**
 * A card as Anki-Connect's {@code cardsInfo} shows one. Kelma's phase becomes Anki's card type and queue numbers;
 * {@code factor} (ease) is left out, as Kelma schedules with FSRS only. The rendered {@code question}, {@code answer}
 * and {@code css}, and {@code nextReviews}, come with Kelma Review's next plugin API part; until then they are empty.
 */
final class CardRecords {
    private static final long DAY_MILLIS = 86_400_000L;

    private CardRecords() {
    }

    static Map<String, Object> of(KelmaCardInfo card, long cardNumber, String modelName, long noteId,
            Map<String, Object> fields) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("cardId", cardNumber);
        record.put("fields", fields);
        record.put("fieldOrder", card.getTemplate());
        record.put("question", "");
        record.put("answer", "");
        record.put("modelName", modelName);
        record.put("ord", card.getTemplate());
        record.put("deckName", card.getDeck());
        record.put("css", "");
        record.put("interval", card.getIntervalDays());
        record.put("note", noteId);
        record.put("type", type(card.getPhase()));
        record.put("queue", queue(card));
        record.put("due", due(card));
        record.put("reps", card.getReviews());
        record.put("lapses", card.getLapses());
        record.put("left", 0);
        record.put("mod", card.getModifiedAtMillis() / 1000);
        record.put("nextReviews", List.of());
        record.put("flags", card.getFlag());
        return record;
    }

    /** Anki's card type: 0 new, 1 learning, 2 review, 3 relearning. */
    static int type(String phase) {
        return switch (phase) {
            case "learning" -> 1;
            case "review" -> 2;
            case "relearning" -> 3;
            default -> 0;
        };
    }

    /** Anki's queue: -1 suspended, -2 buried, else the card type's queue (relearning is in learning's). */
    static int queue(KelmaCardInfo card) {
        if (card.getSuspended()) {
            return -1;
        }
        if (card.getBuried()) {
            return -2;
        }
        int type = type(card.getPhase());
        return type == 3 ? 1 : type;
    }

    /** As Anki counts it: a learning card's due time in seconds, a review card's due day, 0 for a new card. */
    static long due(KelmaCardInfo card) {
        Long due = card.getDueAtMillis();
        if (due == null) {
            return 0;
        }
        return switch (type(card.getPhase())) {
            case 1, 3 -> due / 1000;
            case 2 -> due / DAY_MILLIS;
            default -> 0;
        };
    }
}
