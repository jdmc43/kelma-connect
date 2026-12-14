package tech.kelma.plugin;

import java.util.Objects;

/**
 * A word operation, as KelmaSync takes them.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaWordOperation {
    private final String id;
    private final String op;
    private final String language;
    private final String lemma;
    private final String state;
    private final Long atMillis;
    private final String noteGuid;
    private final String how;
    private final String form;
    private final String headword;
    private final String pos;
    private final java.util.List<String> forms;
    private final String meaning;
    private final String source;

    public KelmaWordOperation(
            String id,
            String op,
            String language,
            String lemma,
            String state,
            Long atMillis,
            String noteGuid,
            String how,
            String form,
            String headword,
            String pos,
            java.util.List<String> forms,
            String meaning,
            String source) {
        this.id = id;
        this.op = op;
        this.language = language;
        this.lemma = lemma;
        this.state = state;
        this.atMillis = atMillis;
        this.noteGuid = noteGuid;
        this.how = how;
        this.form = form;
        this.headword = headword;
        this.pos = pos;
        this.forms = forms;
        this.meaning = meaning;
        this.source = source;
    }

    public String getId() {
        return id;
    }

    public String getOp() {
        return op;
    }

    public String getLanguage() {
        return language;
    }

    public String getLemma() {
        return lemma;
    }

    public String getState() {
        return state;
    }

    public Long getAtMillis() {
        return atMillis;
    }

    public String getNoteGuid() {
        return noteGuid;
    }

    public String getHow() {
        return how;
    }

    public String getForm() {
        return form;
    }

    public String getHeadword() {
        return headword;
    }

    public String getPos() {
        return pos;
    }

    public java.util.List<String> getForms() {
        return forms;
    }

    public String getMeaning() {
        return meaning;
    }

    public String getSource() {
        return source;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaWordOperation other
                && Objects.equals(id, other.id) && Objects.equals(op, other.op) && Objects.equals(language, other.language) && Objects.equals(lemma, other.lemma) && Objects.equals(state, other.state) && Objects.equals(atMillis, other.atMillis) && Objects.equals(noteGuid, other.noteGuid) && Objects.equals(how, other.how) && Objects.equals(form, other.form) && Objects.equals(headword, other.headword) && Objects.equals(pos, other.pos) && Objects.equals(forms, other.forms) && Objects.equals(meaning, other.meaning) && Objects.equals(source, other.source);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, op, language, lemma, state, atMillis, noteGuid, how, form, headword, pos, forms, meaning, source);
    }

    @Override
    public String toString() {
        return "KelmaWordOperation(" + "id=" + id + ", " + "op=" + op + ", " + "language=" + language + ", " + "lemma=" + lemma + ", " + "state=" + state + ", " + "atMillis=" + atMillis + ", " + "noteGuid=" + noteGuid + ", " + "how=" + how + ", " + "form=" + form + ", " + "headword=" + headword + ", " + "pos=" + pos + ", " + "forms=" + forms + ", " + "meaning=" + meaning + ", " + "source=" + source + ")";
    }
}
