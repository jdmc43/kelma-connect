package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaReview;

/** Anki-Connect's card and deck actions: suspending, due checks, intervals, answering, rescheduling and decks. */
final class CardActions {
    private static final Pattern DAYS = Pattern.compile("^\\s*(\\d+)(?:\\s*-\\s*(\\d+))?\\s*(!?)\\s*$");

    private final Lookups lookups;

    CardActions(Lookups lookups) {
        this.lookups = lookups;
    }

    void registerInto(LegacyApi api) {
        api.register("suspend", (params, call) -> Lookups.kelma(() ->
                suspend(params.ids("cards"), params.bool("suspend", true))));
        api.register("unsuspend", (params, call) -> Lookups.kelma(() -> {
            List<Long> cards = params.ids("cards");
            lookups.collection.setSuspended(lookups.cardIds(existing(cards)), false);
            return null;
        }));
        api.register("suspended", (params, call) -> Lookups.kelma(() ->
                card(Params.integer(params.raw("card"), "card")).getSuspended()));
        api.register("areDue", (params, call) -> Lookups.kelma(() -> areDue(params.ids("cards"))));
        api.register("getIntervals", (params, call) -> Lookups.kelma(() ->
                intervals(params.ids("cards"), params.bool("complete", false))));
        api.register("forgetCards", (params, call) -> Lookups.kelma(() -> {
            lookups.collection.reset(lookups.cardIds(existing(params.ids("cards"))));
            return null;
        }));
        api.register("relearnCards", (params, call) -> Lookups.kelma(() -> relearn(params.ids("cards"))));
        api.register("answerCards", (params, call) -> Lookups.kelma(() -> answer(params.list("answers"))));
        api.register("setDueDate", (params, call) -> Lookups.kelma(() ->
                setDueDate(params.ids("cards"), params.text("days"))));
        api.register("deckNamesAndIds", (params, call) -> Lookups.kelma(this::deckNamesAndIds));
        api.register("getDecks", (params, call) -> Lookups.kelma(() -> decksOf(params.ids("cards"))));
        api.register("changeDeck", (params, call) -> Lookups.kelma(() -> {
            lookups.collection.moveCards(lookups.cardIds(existing(params.ids("cards"))), params.text("deck"));
            return null;
        }));
        api.register("deleteDecks", (params, call) -> Lookups.kelma(() ->
                deleteDecks(params.list("decks"), params.bool("cardsToo", false))));
        api.register("deckNameFromId", (params, call) -> Lookups.kelma(() ->
                deckNameFromId(Params.integer(params.raw("deckId"), "deckId"))));
    }

    /** The cards among these numbers that exist, as numbers. */
    private List<Long> existing(List<Long> cards) {
        return new ArrayList<>(lookups.cardsByNumber(cards).keySet());
    }

    private KelmaCardInfo card(long number) {
        KelmaCardInfo card = lookups.cardsByNumber(List.of(number)).get(number);
        if (card == null) {
            throw new ActionError("Card was not found: " + number);
        }
        return card;
    }

    /** True when any card changed. */
    private boolean suspend(List<Long> cards, boolean suspend) {
        List<Long> changing = new ArrayList<>();
        lookups.cardsByNumber(cards).forEach((number, card) -> {
            if (card.getSuspended() != suspend) {
                changing.add(number);
            }
        });
        if (!changing.isEmpty()) {
            lookups.collection.setSuspended(lookups.cardIds(changing), suspend);
        }
        return !changing.isEmpty();
    }

    /** A new card is due; another is due when its due time has come. A card that doesn't exist fails, as it did. */
    private List<Boolean> areDue(List<Long> cards) {
        Map<Long, KelmaCardInfo> found = lookups.cardsByNumber(cards);
        long now = System.currentTimeMillis();
        List<Boolean> due = new ArrayList<>();
        for (long number : cards) {
            KelmaCardInfo card = found.get(number);
            if (card == null) {
                throw new ActionError("list index out of range");
            }
            due.add("new".equals(card.getPhase()) || card.getDueAtMillis() == null || card.getDueAtMillis() <= now);
        }
        return due;
    }

    /** Each card's latest interval (or, [complete], all of them): days, or negative seconds while learning. */
    private List<Object> intervals(List<Long> cards, boolean complete) {
        Map<Long, KelmaCardInfo> found = lookups.cardsByNumber(cards);
        List<Long> cardIds = found.values().stream().map(KelmaCardInfo::getId).toList();
        Map<Long, List<KelmaReview>> history = new LinkedHashMap<>();
        lookups.collection.reviews(cardIds).forEach(review ->
                history.computeIfAbsent(review.getCardId(), id -> new ArrayList<>()).add(review));
        List<Object> intervals = new ArrayList<>();
        for (long number : cards) {
            KelmaCardInfo card = found.get(number);
            if (card == null || "new".equals(card.getPhase())) {
                intervals.add(0);
                continue;
            }
            List<KelmaReview> answers = history.getOrDefault(card.getId(), List.of());
            List<Long> values = new ArrayList<>();
            answers.forEach(review -> values.add((long) review.getIntervalDays()));
            if (!values.isEmpty() && values.get(values.size() - 1) == 0) {
                // KelmaSync hasn't filled in the latest answer's interval yet: it's the card's own.
                values.set(values.size() - 1, latestInterval(card, answers.get(answers.size() - 1)));
            }
            if (complete) {
                intervals.add(values);
            } else if (values.isEmpty()) {
                throw new ActionError("list index out of range");
            } else {
                intervals.add(values.get(values.size() - 1));
            }
        }
        return intervals;
    }

    /** The interval a card's latest answer set: days in review, else negative seconds until it's due, as Anki has. */
    private static long latestInterval(KelmaCardInfo card, KelmaReview latest) {
        if (card.getIntervalDays() > 0 || card.getDueAtMillis() == null) {
            return card.getIntervalDays();
        }
        return -Math.max(0, (card.getDueAtMillis() - latest.getId()) / 1000);
    }

    /** A real Forgot for each card in review; any other card fails the whole request before anything changes. */
    private Object relearn(List<Long> cards) {
        Map<Long, KelmaCardInfo> found = lookups.cardsByNumber(cards);
        for (Map.Entry<Long, KelmaCardInfo> each : found.entrySet()) {
            if (!"review".equals(each.getValue().getPhase())) {
                throw new ActionError("Card " + each.getKey() + " is not in review, so it can't be relearned");
            }
        }
        found.values().forEach(card -> lookups.collection.answer(card.getId(), 1, 0));
        return null;
    }

    /** Each answer's card answered (ease 1 to 4); all eases are checked first. False for a card that's gone. */
    private List<Boolean> answer(List<Object> answers) {
        List<long[]> checked = new ArrayList<>();
        for (Object item : answers) {
            if (!(item instanceof Map<?, ?> answer)) {
                throw new ActionError("each answer must be an object with cardId and ease");
            }
            long ease = Params.integer(answer.get("ease"), "ease");
            if (ease < 1 || ease > 4) {
                throw new ActionError("ease must be between 1 and 4");
            }
            checked.add(new long[] {Params.integer(answer.get("cardId"), "cardId"), ease});
        }
        List<Boolean> answered = new ArrayList<>();
        for (long[] answer : checked) {
            KelmaCardInfo card = lookups.cardsByNumber(List.of(answer[0])).get(answer[0]);
            if (card != null) {
                lookups.collection.answer(card.getId(), (int) answer[1], 0);
            }
            answered.add(card != null);
        }
        return answered;
    }

    /** Anki's days: "0" today, "3" in three days, "3-7" a day between; a final "!" (set the interval) is accepted. */
    record DueDays(int from, int to) {
        /** The days [text] means, or null when it isn't Anki's days. */
        static DueDays parse(String text) {
            Matcher matcher = DAYS.matcher(text);
            if (!matcher.matches()) {
                return null;
            }
            try {
                int from = Integer.parseInt(matcher.group(1));
                return new DueDays(from, matcher.group(2) == null ? from : Integer.parseInt(matcher.group(2)));
            } catch (NumberFormatException tooLarge) {
                return null;
            }
        }

        /** One card's day: a day in the range, chosen at random. */
        int day() {
            return from >= to ? from : ThreadLocalRandom.current().nextInt(from, to + 1);
        }
    }

    private boolean setDueDate(List<Long> cards, String days) {
        DueDays due = DueDays.parse(days);
        if (due == null) {
            throw new ActionError("Invalid days: " + days + " (use a number of days, such as 0, 3 or 3-7)");
        }
        for (long cardId : lookups.cardIds(existing(cards))) {
            lookups.collection.setDueDate(List.of(cardId), due.day());
        }
        return true;
    }

    private Map<String, Long> deckNamesAndIds() {
        Map<String, Long> decks = new LinkedHashMap<>();
        for (KelmaDeck deck : lookups.collection.decks()) {
            decks.put(deck.getName(), Ids.of(deck.getName()));
        }
        return decks;
    }

    private Map<String, List<Long>> decksOf(List<Long> cards) {
        Map<Long, KelmaCardInfo> found = lookups.cardsByNumber(cards);
        Map<String, List<Long>> decks = new LinkedHashMap<>();
        for (long number : cards) {
            KelmaCardInfo card = found.get(number);
            if (card == null) {
                throw new ActionError("Card was not found: " + number);
            }
            decks.computeIfAbsent(card.getDeck(), deck -> new ArrayList<>()).add(number);
        }
        return decks;
    }

    /** Decks go with their cards, as since Anki 2.1.28. */
    private Object deleteDecks(List<Object> decks, boolean cardsToo) {
        if (!cardsToo) {
            throw new ActionError("Since Anki 2.1.28 it's not possible to delete decks without deleting cards as well");
        }
        List<String> names = lookups.collection.decks().stream().map(KelmaDeck::getName).toList();
        for (Object deck : decks) {
            String name = String.valueOf(deck);
            if (names.stream().anyMatch(name::equalsIgnoreCase)) {
                lookups.collection.deleteDeck(name);
            }
        }
        return null;
    }

    private String deckNameFromId(long id) {
        return lookups.collection.decks().stream().map(KelmaDeck::getName).filter(name -> Ids.of(name) == id)
                .findFirst().orElseThrow(() -> new ActionError("deck was not found: " + id));
    }
}
