package tech.kelma.plugin;

import java.util.List;
import java.util.Objects;

/**
 * A note type to make; cloze for cloze deletions. A Kotlin data class in Kelma Review; this compile-only copy has
 * its JVM shape.
 */
public final class KelmaNewNoteType {
    private final String name;
    private final List<String> fields;
    private final List<KelmaTemplate> templates;
    private final String css;
    private final boolean cloze;

    public KelmaNewNoteType(String name, List<String> fields, List<KelmaTemplate> templates) {
        this(name, fields, templates, "", false);
    }

    public KelmaNewNoteType(String name, List<String> fields, List<KelmaTemplate> templates, String css) {
        this(name, fields, templates, css, false);
    }

    public KelmaNewNoteType(
            String name,
            List<String> fields,
            List<KelmaTemplate> templates,
            String css,
            boolean cloze) {
        this.name = name;
        this.fields = fields;
        this.templates = templates;
        this.css = css;
        this.cloze = cloze;
    }

    public String getName() {
        return name;
    }

    public List<String> getFields() {
        return fields;
    }

    public List<KelmaTemplate> getTemplates() {
        return templates;
    }

    public String getCss() {
        return css;
    }

    public boolean getCloze() {
        return cloze;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaNewNoteType other && Objects.equals(name, other.name)
                && Objects.equals(fields, other.fields) && Objects.equals(templates, other.templates)
                && Objects.equals(css, other.css) && cloze == other.cloze;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, fields, templates, css, cloze);
    }

    @Override
    public String toString() {
        return "KelmaNewNoteType(" + "name=" + name + ", " + "fields=" + fields + ", " +
                "templates=" + templates + ", " + "css=" + css + ", " + "cloze=" + cloze + ")";
    }
}
