package tech.kelma.connect;

import java.util.ArrayList;
import java.util.List;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaDeckOptions;
import tech.kelma.plugin.KelmaPreset;

/**
 * Anki's deck options groups (presets) over Kelma's: a Kelma deck either uses a preset or has options of its own.
 * A preset is a group numbered from its id; a deck's own options are a group of one, numbered and named as the deck
 * is. Both APIs see the same groups.
 */
final class OptionGroups {
    private final KelmaCollection collection;

    OptionGroups(KelmaCollection collection) {
        this.collection = collection;
    }

    /** A group: a preset, or one deck's own options. */
    record Group(long id, String name, KelmaPreset preset, String deck, KelmaDeckOptions options) {
        static Group of(KelmaPreset preset) {
            return new Group(Ids.of(preset.getId()), preset.getName(), preset, null, preset.getOptions());
        }
    }

    KelmaDeck deck(String name) {
        return collection.decks().stream().filter(deck -> deck.getName().equalsIgnoreCase(name)).findFirst()
                .orElse(null);
    }

    /** The group [deck] uses, or null when there's no such deck. */
    Group ofDeck(String name) {
        KelmaDeck deck = deck(name);
        if (deck == null) {
            return null;
        }
        if (deck.getPresetId() != null) {
            Group group = find(Ids.of(deck.getPresetId()));
            if (group != null) {
                return group;
            }
        }
        return new Group(Ids.of(deck.getName()), deck.getName(), null, deck.getName(),
                collection.deckOptions(deck.getName()));
    }

    /** The group numbered [id], or null. */
    Group find(long id) {
        for (KelmaPreset preset : collection.presets()) {
            if (Ids.of(preset.getId()) == id) {
                return Group.of(preset);
            }
        }
        return collection.decks().stream().filter(deck -> Ids.of(deck.getName()) == id).findFirst()
                .filter(deck -> deck.getPresetId() == null).map(deck -> ofDeck(deck.getName())).orElse(null);
    }

    /** Every group: the presets, then the decks with options of their own. */
    List<Group> all() {
        List<Group> groups = new ArrayList<>();
        collection.presets().forEach(preset -> groups.add(Group.of(preset)));
        for (KelmaDeck deck : collection.decks()) {
            if (deck.getPresetId() == null) {
                groups.add(ofDeck(deck.getName()));
            }
        }
        return groups;
    }

    /** The group number a deck's record shows. */
    static long idOf(KelmaDeck deck) {
        return Ids.of(deck.getPresetId() != null ? deck.getPresetId() : deck.getName());
    }
}
