package tech.kelma.plugin;

import java.util.Objects;

/**
 * The learner's correction: a form is, or isn't, a form of a lemma.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWordForm {
    private final String form;
    private final String lemma;
    private final String action;

    public KelmaWordForm(
            String form,
            String lemma,
            String action) {
        this.form = form;
        this.lemma = lemma;
        this.action = action;
    }

    public String getForm() {
        return form;
    }

    public String getLemma() {
        return lemma;
    }

    public String getAction() {
        return action;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWordForm other
                && Objects.equals(form, other.form) && Objects.equals(lemma, other.lemma) && Objects.equals(action, other.action);
    }

    @Override
    public int hashCode() {
        return Objects.hash(form, lemma, action);
    }

    @Override
    public String toString() {
        return "KelmaWordForm(" + "form=" + form + ", " + "lemma=" + lemma + ", " + "action=" + action + ")";
    }
}
