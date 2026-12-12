package tech.kelma.plugin;

import java.util.List;
import java.util.Objects;

/**
 * The deck options a plugin reads and changes, in the Options screen's terms.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaDeckOptions {
    private final int newCardsPerDay;
    private final int maximumReviewsPerDay;
    private final List<Integer> learningStepsMinutes;
    private final List<Integer> relearningStepsMinutes;
    private final double desiredRetention;
    private final int maximumIntervalDays;
    private final int maximumAnswerSeconds;
    private final boolean autoplayAudio;
    private final boolean buryNewSiblings;
    private final boolean buryReviewSiblings;
    private final boolean buryInterdayLearningSiblings;
    private final boolean usePrerequisites;

    public KelmaDeckOptions(
            int newCardsPerDay,
            int maximumReviewsPerDay,
            List<Integer> learningStepsMinutes,
            List<Integer> relearningStepsMinutes,
            double desiredRetention,
            int maximumIntervalDays,
            int maximumAnswerSeconds,
            boolean autoplayAudio,
            boolean buryNewSiblings,
            boolean buryReviewSiblings,
            boolean buryInterdayLearningSiblings,
            boolean usePrerequisites) {
        this.newCardsPerDay = newCardsPerDay;
        this.maximumReviewsPerDay = maximumReviewsPerDay;
        this.learningStepsMinutes = learningStepsMinutes;
        this.relearningStepsMinutes = relearningStepsMinutes;
        this.desiredRetention = desiredRetention;
        this.maximumIntervalDays = maximumIntervalDays;
        this.maximumAnswerSeconds = maximumAnswerSeconds;
        this.autoplayAudio = autoplayAudio;
        this.buryNewSiblings = buryNewSiblings;
        this.buryReviewSiblings = buryReviewSiblings;
        this.buryInterdayLearningSiblings = buryInterdayLearningSiblings;
        this.usePrerequisites = usePrerequisites;
    }

    public int getNewCardsPerDay() {
        return newCardsPerDay;
    }

    public int getMaximumReviewsPerDay() {
        return maximumReviewsPerDay;
    }

    public List<Integer> getLearningStepsMinutes() {
        return learningStepsMinutes;
    }

    public List<Integer> getRelearningStepsMinutes() {
        return relearningStepsMinutes;
    }

    public double getDesiredRetention() {
        return desiredRetention;
    }

    public int getMaximumIntervalDays() {
        return maximumIntervalDays;
    }

    public int getMaximumAnswerSeconds() {
        return maximumAnswerSeconds;
    }

    public boolean getAutoplayAudio() {
        return autoplayAudio;
    }

    public boolean getBuryNewSiblings() {
        return buryNewSiblings;
    }

    public boolean getBuryReviewSiblings() {
        return buryReviewSiblings;
    }

    public boolean getBuryInterdayLearningSiblings() {
        return buryInterdayLearningSiblings;
    }

    public boolean getUsePrerequisites() {
        return usePrerequisites;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaDeckOptions other
                && newCardsPerDay == other.newCardsPerDay
                && maximumReviewsPerDay == other.maximumReviewsPerDay
                && Objects.equals(learningStepsMinutes, other.learningStepsMinutes)
                && Objects.equals(relearningStepsMinutes, other.relearningStepsMinutes)
                && Double.compare(desiredRetention, other.desiredRetention) == 0
                && maximumIntervalDays == other.maximumIntervalDays
                && maximumAnswerSeconds == other.maximumAnswerSeconds
                && autoplayAudio == other.autoplayAudio
                && buryNewSiblings == other.buryNewSiblings
                && buryReviewSiblings == other.buryReviewSiblings
                && buryInterdayLearningSiblings == other.buryInterdayLearningSiblings
                && usePrerequisites == other.usePrerequisites;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                newCardsPerDay,
                maximumReviewsPerDay,
                learningStepsMinutes,
                relearningStepsMinutes,
                desiredRetention,
                maximumIntervalDays,
                maximumAnswerSeconds,
                autoplayAudio,
                buryNewSiblings,
                buryReviewSiblings,
                buryInterdayLearningSiblings,
                usePrerequisites);
    }

    @Override
    public String toString() {
        return "KelmaDeckOptions("
                + "newCardsPerDay=" + newCardsPerDay
                + ", maximumReviewsPerDay=" + maximumReviewsPerDay
                + ", learningStepsMinutes=" + learningStepsMinutes
                + ", relearningStepsMinutes=" + relearningStepsMinutes
                + ", desiredRetention=" + desiredRetention
                + ", maximumIntervalDays=" + maximumIntervalDays
                + ", maximumAnswerSeconds=" + maximumAnswerSeconds
                + ", autoplayAudio=" + autoplayAudio
                + ", buryNewSiblings=" + buryNewSiblings
                + ", buryReviewSiblings=" + buryReviewSiblings
                + ", buryInterdayLearningSiblings=" + buryInterdayLearningSiblings
                + ", usePrerequisites=" + usePrerequisites
                + ")";
    }
}
