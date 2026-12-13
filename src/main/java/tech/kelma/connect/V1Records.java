package tech.kelma.connect;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaNextReview;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaNoteType;
import tech.kelma.plugin.KelmaReview;
import tech.kelma.plugin.KelmaTemplate;

/**
 * API v1's records made from Kelma's: notes, cards and their scheduling, decks, presets, note types and reviews.
 * Ids are decimal strings and times RFC 3339 UTC. Kelma schedules with FSRS only, so SM-2 ease is 0 and each card's
 * FSRS memory is given; Anki settings Kelma doesn't have are left out of presets.
 */
final class V1Records {
    static final List<String> RATINGS = List.of("again", "hard", "good", "easy");

    private V1Records() {
    }

    /** A JSON object with these keys and values, in this order. */
    static Map<String, Object> object(Object... pairs) {
        Map<String, Object> object = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            object.put((String) pairs[i], pairs[i + 1]);
        }
        return object;
    }

    static String timestamp(long millis) {
        return Instant.ofEpochMilli(millis).toString();
    }

    static Map<String, Object> summary(long id, String name) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("id", String.valueOf(id));
        summary.put("name", name);
        return summary;
    }

    static Map<String, Object> deckSummary(String deck) {
        return summary(Ids.of(deck), deck);
    }

    static Map<String, Object> note(Ids ids, KelmaNote note, String noteTypeName) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", String.valueOf(ids.note(note.getGuid())));
        record.put("noteType", summary(Ids.noteType(note.getNoteTypeId()), noteTypeName));
        record.put("fields", new LinkedHashMap<>(note.getFields()));
        record.put("tags", note.getTags());
        List<String> cards = new ArrayList<>();
        note.getCardIds().forEach(card -> cards.add(String.valueOf(ids.card(card))));
        record.put("cardIds", cards);
        record.put("modifiedAt", timestamp(note.getModifiedAtMillis()));
        return record;
    }

    static Map<String, Object> card(Ids ids, KelmaCardInfo card, Double desiredRetention) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", String.valueOf(ids.card(card.getId())));
        record.put("noteId", String.valueOf(ids.note(card.getNoteGuid())));
        record.put("deck", deckSummary(card.getDeck()));
        record.put("homeDeck", null);
        record.put("templateIndex", card.getTemplate());
        record.put("flags", card.getFlag());
        record.put("modifiedAt", timestamp(card.getModifiedAtMillis()));
        record.put("scheduling", scheduling(card, desiredRetention));
        return record;
    }

    /** A card's {@code SchedulingState}. A new card's due is its place among new cards, which Kelma doesn't number. */
    static Map<String, Object> scheduling(KelmaCardInfo card, Double desiredRetention) {
        String type = switch (String.valueOf(card.getPhase())) {
            case "learning", "review", "relearning" -> card.getPhase();
            default -> "new";
        };
        String queue;
        if (card.getSuspended()) {
            queue = "suspended";
        } else if (card.getBuried()) {
            queue = "buriedByUser";
        } else if (type.equals("new")) {
            queue = "new";
        } else if (type.equals("review")) {
            queue = "review";
        } else {
            queue = "learning";
        }
        Map<String, Object> due = new LinkedHashMap<>();
        if (type.equals("new") || card.getDueAtMillis() == null) {
            due.put("kind", "position");
            due.put("position", 0);
        } else {
            due.put("kind", "timestamp");
            due.put("at", timestamp(card.getDueAtMillis()));
        }
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("type", type);
        state.put("queue", queue);
        state.put("due", due);
        state.put("intervalDays", Math.max(0, card.getIntervalDays()));
        state.put("learningIntervalSeconds", null);
        state.put("remainingSteps", 0);
        state.put("repetitions", card.getReviews());
        state.put("lapses", card.getLapses());
        state.put("sm2EasePermille", 0);
        if (card.getStability() != null && card.getDifficulty() != null) {
            Map<String, Object> memory = new LinkedHashMap<>();
            memory.put("difficulty", Math.max(0, Math.min(10, card.getDifficulty())));
            memory.put("stabilityDays", Math.max(0, card.getStability()));
            state.put("fsrsMemory", memory);
        } else {
            state.put("fsrsMemory", null);
        }
        state.put("desiredRetention", desiredRetention);
        return state;
    }

    /** An interval as review history stores it: days, or a learning step as negative seconds. */
    static Map<String, Object> interval(long value) {
        return interval(Math.abs(value), value < 0 ? "seconds" : "days");
    }

    static Map<String, Object> interval(long value, String unit) {
        Map<String, Object> interval = new LinkedHashMap<>();
        interval.put("value", value);
        interval.put("unit", unit);
        return interval;
    }

    /** The answers a card offers now, with when each brings it back. */
    static List<Map<String, Object>> predictions(List<KelmaNextReview> next, long now) {
        List<Map<String, Object>> answers = new ArrayList<>();
        for (KelmaNextReview review : next) {
            if (review.getAnswer() < 1 || review.getAnswer() > 4) {
                continue;
            }
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("rating", RATINGS.get(review.getAnswer() - 1));
            long seconds = Math.max(0, (review.getDueAtMillis() - now) / 1000);
            answer.put("label", CardRecords.label(review));
            answer.put("interval", review.getIntervalDays() > 0 ? interval(review.getIntervalDays())
                    : interval(seconds, "seconds"));
            answers.add(answer);
        }
        return answers;
    }

    static Map<String, Object> review(Ids ids, KelmaReview review) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", String.valueOf(review.getId()));
        record.put("cardId", String.valueOf(ids.card(review.getCardId())));
        record.put("answeredAt", timestamp(review.getId()));
        record.put("rating", review.getAnswer() >= 1 && review.getAnswer() <= 4
                ? RATINGS.get(review.getAnswer() - 1) : null);
        record.put("interval", interval(review.getIntervalDays()));
        record.put("previousInterval", interval(review.getPreviousIntervalDays()));
        record.put("factor", Map.of());
        record.put("elapsedMs", Math.max(0, review.getTakenMillis()));
        record.put("kind", switch (String.valueOf(review.getKind())) {
            case "learning", "relearning", "manual" -> review.getKind();
            case "early" -> "filtered";
            default -> "review";
        });
        record.put("syncSequence", 0);
        return record;
    }

    static Map<String, Object> deck(KelmaDeck deck) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", String.valueOf(Ids.of(deck.getName())));
        record.put("name", deck.getName());
        record.put("kind", "normal");
        record.put("presetId", String.valueOf(OptionGroups.idOf(deck)));
        return record;
    }

    static Map<String, Object> noteType(KelmaNoteType type) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("name", type.getName());
        record.put("kind", type.getCloze() ? "cloze" : "normal");
        List<Map<String, Object>> fields = new ArrayList<>();
        for (String name : type.getFields()) {
            Map<String, Object> field = new LinkedHashMap<>();
            field.put("name", name);
            field.put("fontFamily", "Arial");
            field.put("fontSize", 20);
            field.put("description", "");
            field.put("sticky", false);
            field.put("rtl", false);
            field.put("plainText", false);
            field.put("collapsed", false);
            field.put("excludeFromSearch", false);
            fields.add(field);
        }
        record.put("fields", fields);
        List<Map<String, Object>> templates = new ArrayList<>();
        for (KelmaTemplate template : type.getTemplates()) {
            Map<String, Object> tmpl = new LinkedHashMap<>();
            tmpl.put("name", template.getName());
            tmpl.put("questionHtml", template.getFront());
            tmpl.put("answerHtml", template.getBack());
            tmpl.put("browserQuestionHtml", "");
            tmpl.put("browserAnswerHtml", "");
            tmpl.put("deck", null);
            tmpl.put("browserFontFamily", "Arial");
            tmpl.put("browserFontSize", 20);
            templates.add(tmpl);
        }
        record.put("templates", templates);
        record.put("css", type.getCss());
        record.put("sortField", type.getFields().isEmpty() ? "" : type.getFields().get(0));
        record.put("latexHeader", "");
        record.put("latexFooter", "");
        record.put("latexSvg", false);
        record.put("id", String.valueOf(Ids.noteType(type.getId())));
        record.put("modifiedAt", timestamp(0));
        return record;
    }

    static Map<String, Object> preset(OptionGroups.Group group) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", String.valueOf(group.id()));
        record.put("name", group.name());
        record.put("settings", V1PresetSettings.of(group.options()));
        record.put("modifiedAt", timestamp(0));
        return record;
    }
}
