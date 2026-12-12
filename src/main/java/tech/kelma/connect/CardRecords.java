package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaNextReview;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaRenderedCard;

/**
 * A card as Anki-Connect's {@code cardsInfo} shows one. Kelma's phase becomes Anki's card type and queue numbers;
 * {@code factor} (ease) is left out, as Kelma schedules with FSRS only. The {@code answer} is Anki's whole answer side:
 * the question, Anki's {@code <hr id=answer>}, then what Kelma's reviewer shows below it.
 */
final class CardRecords {
    private static final long DAY_MILLIS = 86_400_000L;

    private CardRecords() {
    }

    /**
     * {@code cardsInfo}'s records for clients' card numbers, in order ({} for a card that's gone). With [wanted],
     * just those keys; the rendered sides and next intervals are worked out only when wanted.
     */
    static List<Map<String, Object>> info(Lookups lookups, List<Long> numbers, List<Object> wanted) {
        Map<Long, KelmaCardInfo> cards = lookups.cardsByNumber(numbers);
        Map<String, KelmaNote> notes = lookups.notesByGuid(cards.values().stream().map(KelmaCardInfo::getNoteGuid)
                .toList());
        Map<Long, String> modelNames = lookups.modelNames();
        boolean sides = wanted == null || wanted.contains("question") || wanted.contains("answer")
                || wanted.contains("css");
        boolean next = wanted == null || wanted.contains("nextReviews");
        List<Map<String, Object>> records = new ArrayList<>();
        for (long number : numbers) {
            KelmaCardInfo card = cards.get(number);
            KelmaNote note = card == null ? null : notes.get(card.getNoteGuid());
            if (note == null) {
                records.add(Map.of());
                continue;
            }
            Map<String, Object> record = of(card, number, modelNames.getOrDefault(note.getNoteTypeId(), ""),
                    lookups.noteNumber(note.getGuid()), fields(note),
                    sides ? lookups.collection.render(card.getId()) : null,
                    next ? lookups.collection.nextReviews(card.getId()) : null);
            if (wanted != null) {
                record.keySet().retainAll(wanted);
            }
            records.add(record);
        }
        return records;
    }

    /** {@code {"Front": {"value": "...", "order": 0}, ...}}, in the note type's order. */
    static Map<String, Object> fields(KelmaNote note) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (Map.Entry<String, String> field : note.getFields().entrySet()) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("value", field.getValue());
            value.put("order", fields.size());
            fields.put(field.getKey(), value);
        }
        return fields;
    }

    /** [rendered] and [next] are null when the request didn't ask for them (they take Kelma some work). */
    static Map<String, Object> of(KelmaCardInfo card, long cardNumber, String modelName, long noteId,
            Map<String, Object> fields, KelmaRenderedCard rendered, List<KelmaNextReview> next) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("cardId", cardNumber);
        record.put("fields", fields);
        record.put("fieldOrder", card.getTemplate());
        record.put("question", rendered == null ? "" : rendered.getQuestion());
        record.put("answer",
                rendered == null ? "" : rendered.getQuestion() + "\n\n<hr id=answer>\n\n" + rendered.getAnswer());
        record.put("modelName", modelName);
        record.put("ord", card.getTemplate());
        record.put("deckName", card.getDeck());
        record.put("css", rendered == null ? "" : rendered.getCss());
        record.put("interval", card.getIntervalDays());
        record.put("note", noteId);
        record.put("type", type(card.getPhase()));
        record.put("queue", queue(card));
        record.put("due", due(card));
        record.put("reps", card.getReviews());
        record.put("lapses", card.getLapses());
        record.put("left", 0);
        record.put("mod", card.getModifiedAtMillis() / 1000);
        record.put("nextReviews", next == null ? List.of() : next.stream().map(CardRecords::label).toList());
        record.put("flags", card.getFlag());
        return record;
    }

    /** An answer button's label as Anki writes it: <1m, 10m, 3h, 4d, 1.5mo, 2.1y. */
    static String label(KelmaNextReview next) {
        if (next.getIntervalDays() > 0) {
            int days = next.getIntervalDays();
            if (days < 30) {
                return days + "d";
            }
            return days < 365 ? oneDecimal(days / 30.0) + "mo" : oneDecimal(days / 365.0) + "y";
        }
        long seconds = Math.max(0, (next.getDueAtMillis() - System.currentTimeMillis()) / 1000);
        if (seconds < 60) {
            return "<1m";
        }
        if (seconds < 3600) {
            return Math.round(seconds / 60.0) + "m";
        }
        return seconds < 86_400 ? oneDecimal(seconds / 3600.0) + "h" : Math.round(seconds / 86_400.0) + "d";
    }

    private static String oneDecimal(double value) {
        String text = String.format(java.util.Locale.ROOT, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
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
