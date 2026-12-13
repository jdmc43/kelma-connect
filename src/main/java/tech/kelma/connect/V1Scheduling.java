package tech.kelma.connect;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaDeckCounts;
import tech.kelma.plugin.KelmaNextReview;
import tech.kelma.plugin.KelmaReview;

/**
 * API v1's scheduling. A state token is a digest of the session, the card's scheduling and the day, so it stops
 * matching when the card is answered or changed, the account switches or the day turns; nothing needs to be kept.
 * Kelma has no card positions or custom scheduling states.
 */
final class V1Scheduling {
    /** How far ahead Anki shows learning cards when nothing else is due: twenty minutes. */
    static final long LEARN_AHEAD_MILLIS = 20 * 60 * 1000L;

    private final V1Context context;
    private final V1Cards cards;

    V1Scheduling(V1Context context, V1Cards cards) {
        this.context = context;
        this.cards = cards;
    }

    void registerInto(V1Api api) {
        V1Scheduling self = this;
        api.read("scheduling.get", params -> {
            KelmaCardInfo card = context.card(params.entityId("cardId"));
            return V1Records.scheduling(card, cards.retention(card.getDeck(), new LinkedHashMap<>()));
        }).takes("cardId!");
        api.read("scheduling.getQueue", self::queue).takes("fetchLimit");
        api.read("scheduling.predict", params -> self.predict(params.entityId("cardId"))).takes("cardId!");
        api.read("scheduling.getDue", self::due).takes("cardId!", "includeLearnAhead");
        api.write("scheduling.answer", params -> self.answer(answer(params, ""))).takes("cardId!", "rating!",
                "stateToken!", "elapsedMs");
        api.write("scheduling.answerMany", self::answerMany).takes("answers!");
        api.write("scheduling.reset", self::reset).takes("cardIds!", "restorePosition", "resetCounts", "log");
        api.write("scheduling.setDueDate", self::setDueDate).takes("cardIds!", "days!");
    }

    /** A card's state token in this session today. */
    String token(KelmaCardInfo card) {
        String state = String.join("|", context.session(), String.valueOf(card.getId()), card.getPhase(),
                String.valueOf(card.getDueAtMillis()), String.valueOf(card.getReviews()),
                String.valueOf(card.getLapses()), String.valueOf(card.getModifiedAtMillis()),
                String.valueOf(card.getSuspended()), String.valueOf(card.getBuried()),
                LocalDate.now(ZoneId.systemDefault()).toString());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(state.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Java has no SHA-256", e);
        }
    }

    /** The cards to study next in the deck being studied, and its counts. */
    private Map<String, Object> queue(V1Params params) {
        int limit = (int) params.integer("fetchLimit", 1, 1, 1000);
        String deck = context.currentDeck();
        List<Long> next = context.collection.queue(deck);
        List<KelmaCardInfo> found = context.collection.cards(next.subList(0, Math.min(limit, next.size())));
        List<Map<String, Object>> queued = new ArrayList<>();
        for (KelmaCardInfo card : found) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("cardId", String.valueOf(context.ids.card(card.getId())));
            entry.put("queue", switch (String.valueOf(card.getPhase())) {
                case "learning", "relearning" -> "learning";
                case "review" -> "review";
                default -> "new";
            });
            queued.add(entry);
        }
        List<KelmaDeckCounts> counts = context.collection.deckCounts(List.of(deck));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cards", queued);
        result.put("newCount", counts.isEmpty() ? 0 : counts.get(0).getNewCount());
        result.put("learningCount", counts.isEmpty() ? 0 : counts.get(0).getLearningCount());
        result.put("reviewCount", counts.isEmpty() ? 0 : counts.get(0).getReviewCount());
        return result;
    }

    private Map<String, Object> predict(long id) {
        KelmaCardInfo card = answerable(context.card(id));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cardId", String.valueOf(id));
        result.put("source", "scheduler");
        result.put("stateToken", token(card));
        result.put("answers", V1Records.predictions(context.collection.nextReviews(card.getId()),
                System.currentTimeMillis()));
        return result;
    }

    private static KelmaCardInfo answerable(KelmaCardInfo card) {
        if (card.getSuspended() || card.getBuried()) {
            throw V1Error.invalidState("The card is " + (card.getSuspended() ? "suspended" : "buried") + ".");
        }
        return card;
    }

    private Map<String, Object> due(V1Params params) {
        long id = params.entityId("cardId");
        KelmaCardInfo card = context.card(id);
        boolean ahead = params.bool("includeLearnAhead", false);
        long now = System.currentTimeMillis();
        boolean active = !card.getSuspended() && !card.getBuried();
        boolean fresh = "new".equals(card.getPhase()) || card.getDueAtMillis() == null;
        long dueAt = fresh ? Long.MAX_VALUE : card.getDueAtMillis();
        boolean learning = "learning".equals(card.getPhase()) || "relearning".equals(card.getPhase());
        long tomorrow = LocalDate.now(ZoneId.systemDefault()).plusDays(1).atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli();
        boolean dueNow = active && !fresh && (learning ? dueAt <= now : dueAt < tomorrow);
        boolean learnAhead = active && learning && !dueNow && dueAt <= now + LEARN_AHEAD_MILLIS;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cardId", String.valueOf(id));
        result.put("dueNow", dueNow);
        result.put("available", active && (fresh || dueNow || (ahead && learnAhead)));
        result.put("learnAhead", learnAhead);
        return result;
    }

    /** One answer to give: its card, rating (1 to 4), token and time taken. */
    record Answer(long cardId, int rating, String token, long elapsedMs) {
    }

    static Answer answer(V1Params params, String at) {
        String prefix = at.isEmpty() ? "" : at + "/";
        long card = V1Params.entityId(params.raw("cardId"), prefix + "cardId");
        int rating = rating(params.raw("rating"), prefix + "rating");
        if (!(params.raw("stateToken") instanceof String token) || token.isEmpty()) {
            throw V1Params.missing(prefix + "stateToken", "the token from scheduling.predict");
        }
        long elapsed = params.has("elapsedMs")
                ? V1Params.integer(params.raw("elapsedMs"), prefix + "elapsedMs", 0, Long.MAX_VALUE) : 0;
        return new Answer(card, rating, token, elapsed);
    }

    /** A {@code Rating} as Kelma's answer: 1 Forgot (again) to 4 Quick (easy). */
    static int rating(Object value, String name) {
        int index = V1Records.RATINGS.indexOf(value);
        if (index < 0) {
            throw V1Params.missing(name, "\"again\", \"hard\", \"good\" or \"easy\"");
        }
        return index + 1;
    }

    private Map<String, Object> answer(Answer answer) {
        KelmaCardInfo card = answerable(context.card(answer.cardId()));
        if (!token(card).equals(answer.token())) {
            throw V1Error.conflict("The card changed since scheduling.predict; predict it again.");
        }
        int limit = context.collection.deckOptions(card.getDeck()).getMaximumAnswerSeconds();
        long taken = limit > 0 ? Math.min(answer.elapsedMs(), limit * 1000L) : answer.elapsedMs();
        return answered(answer.cardId(), card, () -> context.collection.answer(card.getId(), answer.rating(), taken));
    }

    /** Answers by [answering], then gives the card's new scheduling and the review the answer added. */
    Map<String, Object> answered(long number, KelmaCardInfo card, Runnable answering) {
        long before = latestReview(card.getId());
        answering.run();
        long after = latestReview(card.getId());
        KelmaCardInfo now = context.card(number);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cardId", String.valueOf(number));
        result.put("reviewId", after > before ? String.valueOf(after) : null);
        result.put("scheduling", V1Records.scheduling(now, cards.retention(now.getDeck(), new LinkedHashMap<>())));
        return result;
    }

    private long latestReview(long cardId) {
        return context.collection.reviews(List.of(cardId)).stream().mapToLong(KelmaReview::getId).max().orElse(0);
    }

    private Map<String, Object> answerMany(V1Params params) {
        List<Object> given = params.list("answers");
        List<Answer> answers = new ArrayList<>();
        for (int i = 0; i < given.size(); i++) {
            V1Params each = V1Params.nested(given.get(i), "answers/" + i, "cardId", "rating", "stateToken",
                    "elapsedMs");
            answers.add(answer(each, "answers/" + i));
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            Answer answer = answers.get(i);
            items.add(V1Context.item(i, () -> answer(answer)));
        }
        return V1Context.items(items);
    }

    /** Reset Card. Kelma always starts the card again as new, keeping its counts and history. */
    private Map<String, Object> reset(V1Params params) {
        List<Long> ids = params.entityIds("cardIds");
        params.bool("restorePosition", true);
        params.bool("resetCounts", false);
        params.bool("log", true);
        Map<Long, KelmaCardInfo> found = context.lookups.cardsByNumber(ids);
        return V1Context.each(ids, id -> {
            KelmaCardInfo card = V1Cards.found(found, id);
            if ("new".equals(card.getPhase())) {
                return V1Context.ack(false);
            }
            context.collection.reset(List.of(card.getId()));
            return V1Context.ack(true);
        });
    }

    private Map<String, Object> setDueDate(V1Params params) {
        List<Long> ids = params.entityIds("cardIds");
        String days = params.text("days");
        CardActions.DueDays due = CardActions.DueDays.parse(days);
        Map<Long, KelmaCardInfo> found = context.lookups.cardsByNumber(ids);
        return V1Context.each(ids, id -> {
            KelmaCardInfo card = V1Cards.found(found, id);
            if (due == null) {
                throw V1Error.invalidParams("Invalid days: " + days + " (use a number of days, such as 0, 3 or 3-7)")
                        .with("pointer", "/days");
            }
            context.collection.setDueDate(List.of(card.getId()), due.day());
            return V1Context.ack(true);
        });
    }

    /** The predictions the reviewer's card offers now. */
    List<Map<String, Object>> predictions(long cardId) {
        List<KelmaNextReview> next = context.collection.nextReviews(cardId);
        return V1Records.predictions(next, System.currentTimeMillis());
    }
}
