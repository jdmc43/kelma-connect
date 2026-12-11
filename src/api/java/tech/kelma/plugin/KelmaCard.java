package tech.kelma.plugin;

/** A card side as HTML and CSS (a Kotlin data class in the app). */
public final class KelmaCard {
    private final String html;
    private final String css;

    public KelmaCard(String html, String css) {
        this.html = html;
        this.css = css;
    }

    public String getHtml() {
        return html;
    }

    public String getCss() {
        return css;
    }
}
