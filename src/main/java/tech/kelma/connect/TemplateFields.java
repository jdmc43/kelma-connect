package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The fields a card template uses: each {@code {{Field}}}, {@code {{filter:Field}}}, and {@code {{#Field}}} or
 * {@code {{^Field}}} section, outside HTML comments; a {@code {{=<% %>=}}} tag changes the delimiters from there on.
 * Only the note type's own fields count, each once, in the order first used.
 */
final class TemplateFields {
    private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern CLOZE = Pattern.compile("(?s)\\{\\{c\\d+::.*?}}");

    private TemplateFields() {
    }

    /** The fields [template] uses, among [fields]. */
    static List<String> used(String template, List<String> fields) {
        return new ArrayList<>(references(template, fields, false));
    }

    /** The fields [template] fills with the {@code cloze} filter, among [fields]. */
    static Set<String> clozeFields(String template, List<String> fields) {
        return references(template, fields, true);
    }

    /** Whether [text] holds a cloze deletion ({@code {{c1::…}}}). */
    static boolean hasCloze(String text) {
        return CLOZE.matcher(text).find();
    }

    private static Set<String> references(String template, List<String> fields, boolean clozeOnly) {
        Set<String> used = new LinkedHashSet<>();
        String text = COMMENT.matcher(template == null ? "" : template).replaceAll("");
        String open = "{{";
        String close = "}}";
        int at = 0;
        while (true) {
            int start = text.indexOf(open, at);
            if (start < 0) {
                break;
            }
            int end = text.indexOf(close, start + open.length());
            if (end < 0) {
                break;
            }
            String tag = text.substring(start + open.length(), end).trim();
            at = end + close.length();
            if (tag.startsWith("=") && tag.endsWith("=") && tag.length() > 2) {
                String[] delimiters = tag.substring(1, tag.length() - 1).trim().split("\\s+");
                if (delimiters.length == 2) {
                    open = delimiters[0];
                    close = delimiters[1];
                }
                continue;
            }
            if (tag.startsWith("!")) {
                continue;
            }
            boolean section = tag.startsWith("#") || tag.startsWith("^") || tag.startsWith("/");
            String name = section ? tag.substring(1).trim() : tag;
            int filters = name.lastIndexOf(':');
            boolean cloze = !section && filters >= 0 && List.of(name.substring(0, filters).split(":")).stream()
                    .anyMatch(filter -> filter.trim().equals("cloze"));
            name = filters >= 0 && !section ? name.substring(filters + 1).trim() : name;
            if (fields.contains(name) && (!clozeOnly || cloze)) {
                used.add(name);
            }
        }
        return used;
    }
}
