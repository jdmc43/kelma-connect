package tech.kelma.connect;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaReview;

/** Anki-Connect's review history and counts, and reading and deleting media. Ease (Anki's factor) isn't Kelma's. */
final class ReviewActions {
    private static final List<String> KINDS = List.of("learning", "review", "relearning", "early", "manual");

    private final Lookups lookups;

    ReviewActions(Lookups lookups) {
        this.lookups = lookups;
    }

    void registerInto(LegacyApi api) {
        api.register("cardReviews", (params, call) -> Lookups.kelma(() ->
                cardReviews(params.text("deck"), Params.integer(params.raw("startID"), "startID"))));
        api.register("getReviewsOfCards", (params, call) -> Lookups.kelma(() -> reviewsOfCards(params.ids("cards"))));
        api.register("getLatestReviewID", (params, call) -> Lookups.kelma(() -> latestReviewId(params.text("deck"))));
        api.register("getNumCardsReviewedToday", (params, call) -> Lookups.kelma(lookups.collection::reviewedToday));
        api.register("getNumCardsReviewedByDay", (params, call) -> Lookups.kelma(() ->
                lookups.collection.reviewedByDay().entrySet().stream()
                        .map(day -> List.<Object>of(day.getKey(), day.getValue())).toList()));
        api.register("retrieveMediaFile", (params, call) -> Lookups.kelma(() -> {
            byte[] bytes = lookups.collection.readMedia(params.text("filename"));
            return bytes == null ? (Object) false : Base64.getEncoder().encodeToString(bytes);
        }));
        api.register("deleteMediaFile", (params, call) -> Lookups.kelma(() -> {
            lookups.collection.deleteMedia(params.text("filename"));
            return null;
        }));
        api.register("getMediaFilesNames", (params, call) -> Lookups.kelma(() -> {
            String pattern = params.optionalText("pattern");
            Pattern glob = glob(pattern == null ? "*" : pattern);
            return lookups.collection.mediaNames().stream().filter(name -> glob.matcher(name).matches()).toList();
        }));
    }

    /** Anki's review kind as a number: 0 learning, 1 review, 2 relearning, 3 early, 4 manual. */
    static int kind(KelmaReview review) {
        int kind = review.getKind() == null ? -1 : KINDS.indexOf(review.getKind());
        return kind < 0 ? 1 : kind;
    }

    /**
     * The answers to cards in [deck] after [startId], as rows: id, card, usn, ease, interval, last interval, factor,
     * time taken, kind.
     */
    private List<List<Object>> cardReviews(String deck, long startId) {
        Map<Long, Long> numbers = deckCards(deck);
        List<List<Object>> rows = new ArrayList<>();
        for (KelmaReview review : lookups.collection.reviews(new ArrayList<>(numbers.keySet()))) {
            if (review.getId() > startId) {
                rows.add(List.of(review.getId(), numbers.get(review.getCardId()), -1, review.getAnswer(),
                        review.getIntervalDays(), review.getPreviousIntervalDays(), 0, review.getTakenMillis(),
                        kind(review)));
            }
        }
        return rows;
    }

    private long latestReviewId(String deck) {
        return lookups.collection.reviews(new ArrayList<>(deckCards(deck).keySet())).stream()
                .mapToLong(KelmaReview::getId).max().orElse(0);
    }

    /** The cards in exactly [deck]: each card's id, and the number clients know it by. */
    private Map<Long, Long> deckCards(String deck) {
        Map<Long, Long> numbers = new LinkedHashMap<>();
        List<Long> found = lookups.collection.searchCards("\"deck:" + NoteInput.escape(deck) + "\"");
        for (KelmaCardInfo card : lookups.collection.cards(found)) {
            if (card.getDeck().equalsIgnoreCase(deck)) {
                numbers.put(card.getId(), lookups.ids.card(card.getId()));
            }
        }
        return numbers;
    }

    private Map<String, List<Map<String, Object>>> reviewsOfCards(List<Long> cards) {
        Map<Long, KelmaCardInfo> found = lookups.cardsByNumber(cards);
        Map<Long, Long> numbers = new LinkedHashMap<>();
        found.forEach((number, card) -> numbers.put(card.getId(), number));
        Map<String, List<Map<String, Object>>> reviews = new LinkedHashMap<>();
        cards.forEach(number -> reviews.put(String.valueOf(number), new ArrayList<>()));
        for (KelmaReview review : lookups.collection.reviews(new ArrayList<>(numbers.keySet()))) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", review.getId());
            row.put("usn", -1);
            row.put("ease", review.getAnswer());
            row.put("ivl", review.getIntervalDays());
            row.put("lastIvl", review.getPreviousIntervalDays());
            row.put("time", review.getTakenMillis());
            row.put("type", kind(review));
            reviews.get(String.valueOf(numbers.get(review.getCardId()))).add(row);
        }
        return reviews;
    }

    /** A file-name pattern as Python's fnmatch reads one: * any text, ? one character, [...] one of these. */
    static Pattern glob(String pattern) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            switch (c) {
                case '*' -> regex.append(".*");
                case '?' -> regex.append('.');
                case '[' -> {
                    int end = pattern.indexOf(']', i + 1);
                    if (end < 0) {
                        regex.append("\\[");
                    } else {
                        String set = pattern.substring(i + 1, end);
                        regex.append('[').append(set.startsWith("!") ? "^" + set.substring(1) : set).append(']');
                        i = end;
                    }
                }
                default -> regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }
}
