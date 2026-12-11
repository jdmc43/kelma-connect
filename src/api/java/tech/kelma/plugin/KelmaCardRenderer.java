package tech.kelma.plugin;

/** A pure transform of a card side's complete HTML and CSS. */
@FunctionalInterface
public interface KelmaCardRenderer {
    KelmaCard render(KelmaCard card);
}
