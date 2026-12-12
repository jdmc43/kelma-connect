package tech.kelma.plugin;

import java.util.Objects;

/**
 * A card's two sides as the reviewer shows them (the answer without the question above it), and their CSS. A
 * Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaRenderedCard {
    private final String question;
    private final String answer;
    private final String css;

    public KelmaRenderedCard(String question, String answer, String css) {
        this.question = question;
        this.answer = answer;
        this.css = css;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public String getCss() {
        return css;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaRenderedCard other && Objects.equals(question, other.question)
                && Objects.equals(answer, other.answer) && Objects.equals(css, other.css);
    }

    @Override
    public int hashCode() {
        return Objects.hash(question, answer, css);
    }

    @Override
    public String toString() {
        return "KelmaRenderedCard(" + "question=" + question + ", " + "answer=" + answer + ", " + "css=" + css + ")";
    }
}
