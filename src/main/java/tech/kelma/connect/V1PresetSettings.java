package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tech.kelma.plugin.KelmaDeckOptions;

/**
 * API v1's {@code PresetSettings} over Kelma's deck options. Kelma schedules with FSRS and has fewer settings than
 * Anki: a patch may name any of Anki's settings (each checked), and those Kelma doesn't have are left alone, as
 * Anki-Connect's {@code saveDeckConfig} does in Kelma.
 */
final class V1PresetSettings {
    private static final Set<String> NUMBER_LISTS = Set.of("learnStepsMinutes", "relearnStepsMinutes",
            "fsrsParameters4", "fsrsParameters5", "fsrsParameters6", "easyDaysPercentages");
    private static final Map<String, Long> COUNTS = Map.of("newPerDay", 0L, "reviewsPerDay", 0L,
            "leechThreshold", 0L, "answerTimeLimitSeconds", 0L, "maximumIntervalDays", 1L,
            "minimumLapseIntervalDays", 1L, "graduatingGoodDays", 1L, "graduatingEasyDays", 1L,
            "newPerDayMinimum", 0L);
    private static final Set<String> NUMBERS = Set.of("initialEase", "easyMultiplier", "hardMultiplier",
            "lapseMultiplier", "intervalMultiplier", "desiredRetention", "historicalRetention",
            "questionDisplaySeconds", "answerDisplaySeconds");
    private static final Set<String> FLAGS = Set.of("disableAutoplay", "showTimer", "stopTimerOnAnswer",
            "waitForAudio", "skipQuestionOnAnswerReplay", "buryNew", "buryReviews", "buryDayLearning");
    private static final Map<String, List<String>> CHOICES = Map.of(
            "newInsertOrder", List.of("due", "random"),
            "newGatherOrder", List.of("deck", "deckThenRandomNotes", "lowestPosition", "highestPosition",
                    "randomNotes", "randomCards"),
            "newSortOrder", List.of("template", "none", "templateThenRandom", "randomNoteThenTemplate",
                    "randomCard"),
            "reviewOrder", List.of("day", "dayThenDeck", "deckThenDay", "intervalAscending", "intervalDescending",
                    "easeAscending", "easeDescending", "retrievabilityAscending", "retrievabilityDescending",
                    "relativeOverdueness", "random", "added", "reverseAdded"),
            "newMix", List.of("mixed", "afterReviews", "beforeReviews"),
            "dayLearningMix", List.of("mixed", "afterReviews", "beforeReviews"),
            "leechAction", List.of("suspend", "tagOnly"),
            "questionAction", List.of("showAnswer", "showReminder"),
            "answerAction", List.of("buryCard", "again", "good", "hard", "showReminder"));
    private static final Set<String> TEXTS = Set.of("ignoreReviewsBefore", "parameterSearch");

    private V1PresetSettings() {
    }

    /** The settings Kelma has. */
    static Map<String, Object> of(KelmaDeckOptions options) {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("learnStepsMinutes", new ArrayList<Object>(options.getLearningStepsMinutes()));
        settings.put("relearnStepsMinutes", new ArrayList<Object>(options.getRelearningStepsMinutes()));
        settings.put("newPerDay", options.getNewCardsPerDay());
        settings.put("reviewsPerDay", options.getMaximumReviewsPerDay());
        settings.put("answerTimeLimitSeconds", options.getMaximumAnswerSeconds());
        settings.put("maximumIntervalDays", options.getMaximumIntervalDays());
        settings.put("desiredRetention", options.getDesiredRetention());
        settings.put("disableAutoplay", !options.getAutoplayAudio());
        settings.put("buryNew", options.getBuryNewSiblings());
        settings.put("buryReviews", options.getBuryReviewSiblings());
        settings.put("buryDayLearning", options.getBuryInterdayLearningSiblings());
        return settings;
    }

    /** Fails for a setting Anki doesn't have, or a value of the wrong kind. */
    static void check(Map<String, Object> patch) {
        for (Map.Entry<String, Object> entry : patch.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            String at = "settings/" + key;
            if (NUMBER_LISTS.contains(key)) {
                if (!(value instanceof List<?> list) || list.stream().anyMatch(item -> !(item instanceof Number))
                        || (key.equals("easyDaysPercentages") && list.size() != 7)) {
                    throw V1Params.missing(at, "an array of numbers");
                }
            } else if (COUNTS.containsKey(key)) {
                V1Params.integer(value, at, COUNTS.get(key), Integer.MAX_VALUE);
            } else if (NUMBERS.contains(key)) {
                if (!(value instanceof Number number) || (!key.endsWith("Retention") && number.doubleValue() < 0)) {
                    throw V1Params.missing(at, "a number");
                }
            } else if (FLAGS.contains(key)) {
                if (!(value instanceof Boolean)) {
                    throw V1Params.missing(at, "true or false");
                }
            } else if (CHOICES.containsKey(key)) {
                if (!CHOICES.get(key).contains(value)) {
                    throw V1Params.missing(at, "one of " + String.join(", ", CHOICES.get(key)));
                }
            } else if (TEXTS.contains(key)) {
                if (!(value instanceof String text)
                        || (key.equals("ignoreReviewsBefore") && !text.matches("^$|^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                    throw V1Params.missing(at, "a string");
                }
            } else {
                throw V1Error.invalidParams("Unknown setting: " + key + ".").with("pointer", "/" + at);
            }
        }
    }

    /** [options] with a checked patch applied. */
    static KelmaDeckOptions patched(KelmaDeckOptions options, Map<String, Object> patch) {
        return new KelmaDeckOptions(
                count(patch, "newPerDay", options.getNewCardsPerDay()),
                count(patch, "reviewsPerDay", options.getMaximumReviewsPerDay()),
                steps(patch, "learnStepsMinutes", options.getLearningStepsMinutes()),
                steps(patch, "relearnStepsMinutes", options.getRelearningStepsMinutes()),
                patch.get("desiredRetention") instanceof Number retention ? retention.doubleValue()
                        : options.getDesiredRetention(),
                count(patch, "maximumIntervalDays", options.getMaximumIntervalDays()),
                count(patch, "answerTimeLimitSeconds", options.getMaximumAnswerSeconds()),
                patch.containsKey("disableAutoplay") ? !(Boolean) patch.get("disableAutoplay")
                        : options.getAutoplayAudio(),
                flag(patch, "buryNew", options.getBuryNewSiblings()),
                flag(patch, "buryReviews", options.getBuryReviewSiblings()),
                flag(patch, "buryDayLearning", options.getBuryInterdayLearningSiblings()),
                options.getUsePrerequisites());
    }

    private static int count(Map<String, Object> patch, String key, int current) {
        return patch.get(key) instanceof Number number ? number.intValue() : current;
    }

    private static boolean flag(Map<String, Object> patch, String key, boolean current) {
        return patch.get(key) instanceof Boolean value ? value : current;
    }

    private static List<Integer> steps(Map<String, Object> patch, String key, List<Integer> current) {
        if (!(patch.get(key) instanceof List<?> list)) {
            return current;
        }
        List<Integer> steps = new ArrayList<>();
        for (Object step : list) {
            double minutes = ((Number) step).doubleValue();
            if (minutes <= 0) {
                throw V1Params.missing("settings/" + key, "an array of positive minutes");
            }
            steps.add((int) Math.max(1, Math.round(minutes)));
        }
        return steps;
    }
}
