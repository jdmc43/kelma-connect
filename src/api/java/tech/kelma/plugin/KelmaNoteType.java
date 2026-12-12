package tech.kelma.plugin;

import java.util.List;
import java.util.Objects;

/**
 * A note type: fields, card templates and styling. A Kotlin data class in Kelma Review; this compile-only copy has
 * its JVM shape.
 */
public final class KelmaNoteType {
    private final long id;
    private final String name;
    private final boolean cloze;
    private final List<String> fields;
    private final List<KelmaTemplate> templates;
    private final String css;

    public KelmaNoteType(
            long id,
            String name,
            boolean cloze,
            List<String> fields,
            List<KelmaTemplate> templates,
            String css) {
        this.id = id;
        this.name = name;
        this.cloze = cloze;
        this.fields = fields;
        this.templates = templates;
        this.css = css;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public boolean getCloze() {
        return cloze;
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

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaNoteType other && id == other.id && Objects.equals(name, other.name)
                && cloze == other.cloze && Objects.equals(fields, other.fields)
                && Objects.equals(templates, other.templates) && Objects.equals(css, other.css);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, cloze, fields, templates, css);
    }

    @Override
    public String toString() {
        return "KelmaNoteType(" + "id=" + id + ", " + "name=" + name + ", " + "cloze=" + cloze + ", " +
                "fields=" + fields + ", " + "templates=" + templates + ", " + "css=" + css + ")";
    }
}
