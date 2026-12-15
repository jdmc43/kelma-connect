package tech.kelma.plugin;

import java.util.Objects;

/**
 * A language's words as Kelma Review keeps them (Words).
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWords {
    private final String language;
    private final java.util.List<KelmaWordMark> marks;
    private final java.util.List<KelmaWordLink> links;
    private final java.util.List<KelmaWordForm> forms;
    private final java.util.List<KelmaUserLemma> userLemmas;
    private final java.util.List<KelmaWordMeaning> meanings;
    private final java.util.List<KelmaWordCard> cards;

    public KelmaWords(
            String language,
            java.util.List<KelmaWordMark> marks,
            java.util.List<KelmaWordLink> links,
            java.util.List<KelmaWordForm> forms,
            java.util.List<KelmaUserLemma> userLemmas,
            java.util.List<KelmaWordMeaning> meanings,
            java.util.List<KelmaWordCard> cards) {
        this.language = language;
        this.marks = marks;
        this.links = links;
        this.forms = forms;
        this.userLemmas = userLemmas;
        this.meanings = meanings;
        this.cards = cards;
    }

    public String getLanguage() {
        return language;
    }

    public java.util.List<KelmaWordMark> getMarks() {
        return marks;
    }

    public java.util.List<KelmaWordLink> getLinks() {
        return links;
    }

    public java.util.List<KelmaWordForm> getForms() {
        return forms;
    }

    public java.util.List<KelmaUserLemma> getUserLemmas() {
        return userLemmas;
    }

    public java.util.List<KelmaWordMeaning> getMeanings() {
        return meanings;
    }

    public java.util.List<KelmaWordCard> getCards() {
        return cards;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWords other
                && Objects.equals(language, other.language) && Objects.equals(marks, other.marks) && Objects.equals(links, other.links) && Objects.equals(forms, other.forms) && Objects.equals(userLemmas, other.userLemmas) && Objects.equals(meanings, other.meanings) && Objects.equals(cards, other.cards);
    }

    @Override
    public int hashCode() {
        return Objects.hash(language, marks, links, forms, userLemmas, meanings, cards);
    }

    @Override
    public String toString() {
        return "KelmaWords(" + "language=" + language + ", " + "marks=" + marks + ", " + "links=" + links + ", " + "forms=" + forms + ", " + "userLemmas=" + userLemmas + ", " + "meanings=" + meanings + ", " + "cards=" + cards + ")";
    }
}
