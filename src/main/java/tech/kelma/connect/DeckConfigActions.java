package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaDeckCounts;
import tech.kelma.plugin.KelmaDeckOptions;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaPreset;

/**
 * Anki-Connect's deck options groups ("deck config") over Kelma's presets, and its deck counts. A Kelma deck either
 * uses a preset or has options of its own; Anki-Connect sees a preset as a group numbered from its id, and a deck's
 * own options as a group of one, numbered as the deck is. Anki's settings Kelma doesn't have are left out.
 */
final class DeckConfigActions {
    /** The number Anki gives its default group, which clients pass to mean "the defaults". */
    private static final long DEFAULT_GROUP = 1;

    private final Lookups lookups;

    DeckConfigActions(Lookups lookups) {
        this.lookups = lookups;
    }

    void registerInto(LegacyApi api) {
        api.register("getDeckConfig", (params, call) -> Lookups.kelma(() -> {
            Group group = groupOfDeck(params.text("deck"));
            return group == null ? (Object) false : group.record();
        }));
        api.register("saveDeckConfig", (params, call) -> Lookups.kelma(() -> save(params.raw("config"))));
        api.register("setDeckConfigId", (params, call) -> Lookups.kelma(() ->
                assign(params.list("decks"), Params.integer(params.raw("configId"), "configId"))));
        api.register("cloneDeckConfigId", (params, call) -> Lookups.kelma(() -> clone(params.text("name"),
                params.has("cloneFrom") ? Params.integer(params.raw("cloneFrom"), "cloneFrom") : DEFAULT_GROUP)));
        api.register("removeDeckConfigId", (params, call) -> Lookups.kelma(() -> {
            Group group = group(Params.integer(params.raw("configId"), "configId"));
            if (group == null || group.preset == null) {
                return false;
            }
            lookups.collection.deletePreset(group.preset.getId());
            return true;
        }));
        api.register("getDeckStats", (params, call) -> Lookups.kelma(() -> stats(params.list("decks"))));
    }

    /** A deck options group: a preset, or one deck's own options. */
    private record Group(long id, String name, KelmaPreset preset, String deck, KelmaDeckOptions options) {
        Map<String, Object> record() {
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("id", id);
            record.put("name", name);
            record.put("new", Map.of("perDay", options.getNewCardsPerDay(),
                    "delays", options.getLearningStepsMinutes(), "bury", options.getBuryNewSiblings()));
            record.put("rev", Map.of("perDay", options.getMaximumReviewsPerDay(),
                    "maxIvl", options.getMaximumIntervalDays(), "bury", options.getBuryReviewSiblings()));
            record.put("lapse", Map.of("delays", options.getRelearningStepsMinutes()));
            record.put("maxTaken", options.getMaximumAnswerSeconds());
            record.put("autoplay", options.getAutoplayAudio());
            record.put("buryInterdayLearning", options.getBuryInterdayLearningSiblings());
            record.put("desiredRetention", options.getDesiredRetention());
            return record;
        }
    }

    private static Group of(KelmaPreset preset) {
        return new Group(Ids.of(preset.getId()), preset.getName(), preset, null, preset.getOptions());
    }

    private KelmaDeck deck(String name) {
        return lookups.collection.decks().stream().filter(deck -> deck.getName().equalsIgnoreCase(name))
                .findFirst().orElse(null);
    }

    private Group groupOfDeck(String name) {
        KelmaDeck deck = deck(name);
        if (deck == null) {
            return null;
        }
        if (deck.getPresetId() != null) {
            return group(Ids.of(deck.getPresetId()));
        }
        return new Group(Ids.of(deck.getName()), deck.getName(), null, deck.getName(),
                lookups.collection.deckOptions(deck.getName()));
    }

    private Group group(long id) {
        for (KelmaPreset preset : lookups.collection.presets()) {
            if (Ids.of(preset.getId()) == id) {
                return of(preset);
            }
        }
        return lookups.collection.decks().stream().filter(deck -> Ids.of(deck.getName()) == id).findFirst()
                .filter(deck -> deck.getPresetId() == null).map(deck -> groupOfDeck(deck.getName())).orElse(null);
    }

    /** Patches a group with the settings given; the rest stay. False when Kelma refuses the change. */
    private boolean save(Object config) {
        if (!(config instanceof Map<?, ?> patch) || patch.get("id") == null) {
            return false;
        }
        Group group = group(Params.integer(patch.get("id"), "id"));
        if (group == null) {
            return false;
        }
        try {
            KelmaDeckOptions options = patched(group.options, patch);
            String name = patch.get("name") instanceof String text ? text.trim() : group.name;
            boolean renamed = !name.equals(group.name);
            if (renamed && (group.preset == null || nameTaken(name, group.preset.getId()))) {
                return false;
            }
            if (group.preset == null) {
                lookups.collection.saveDeckOptions(group.deck, options);
            } else {
                lookups.collection.updatePreset(group.preset.getId(), options);
                if (renamed) {
                    lookups.collection.renamePreset(group.preset.getId(), name);
                }
            }
            return true;
        } catch (ActionError | KelmaPluginException | ClassCastException | ArithmeticException refused) {
            return false;
        }
    }

    private boolean nameTaken(String name, String except) {
        return lookups.collection.presets().stream()
                .anyMatch(preset -> !preset.getId().equals(except) && preset.getName().equalsIgnoreCase(name));
    }

    private static KelmaDeckOptions patched(KelmaDeckOptions options, Map<?, ?> patch) {
        Map<?, ?> fresh = section(patch, "new");
        Map<?, ?> rev = section(patch, "rev");
        Map<?, ?> lapse = section(patch, "lapse");
        return new KelmaDeckOptions(
                number(fresh.get("perDay"), options.getNewCardsPerDay()),
                number(rev.get("perDay"), options.getMaximumReviewsPerDay()),
                minutes(fresh.get("delays"), options.getLearningStepsMinutes()),
                minutes(lapse.get("delays"), options.getRelearningStepsMinutes()),
                patch.get("desiredRetention") instanceof Number retention
                        ? retention.doubleValue() : options.getDesiredRetention(),
                number(rev.get("maxIvl"), options.getMaximumIntervalDays()),
                number(patch.get("maxTaken"), options.getMaximumAnswerSeconds()),
                Params.bool(patch.get("autoplay"), "autoplay", options.getAutoplayAudio()),
                Params.bool(fresh.get("bury"), "new.bury", options.getBuryNewSiblings()),
                Params.bool(rev.get("bury"), "rev.bury", options.getBuryReviewSiblings()),
                Params.bool(patch.get("buryInterdayLearning"), "buryInterdayLearning",
                        options.getBuryInterdayLearningSiblings()),
                options.getUsePrerequisites());
    }

    private static Map<?, ?> section(Map<?, ?> patch, String name) {
        return patch.get(name) instanceof Map<?, ?> section ? section : Map.of();
    }

    private static int number(Object value, int current) {
        return value == null ? current : Math.toIntExact(Params.integer(value, "setting"));
    }

    private static List<Integer> minutes(Object value, List<Integer> current) {
        if (value == null) {
            return current;
        }
        List<Integer> steps = new ArrayList<>();
        for (Object step : (List<?>) value) {
            steps.add(Math.toIntExact(Params.integer(step, "step")));
        }
        return steps;
    }

    /** Has these decks use group [id]; false when it or any deck doesn't exist, or Kelma can't share the options. */
    private boolean assign(List<Object> names, long id) {
        Group group = group(id);
        List<KelmaDeck> decks = names.stream().map(name -> deck(String.valueOf(name))).toList();
        if (group == null || decks.contains(null)) {
            return false;
        }
        if (group.preset == null && decks.stream().anyMatch(deck -> !deck.getName().equals(group.deck))) {
            return false;
        }
        String presetId = group.preset == null ? null : group.preset.getId();
        decks.forEach(deck -> lookups.collection.assignPreset(deck.getName(), presetId));
        return true;
    }

    /** A new preset from a group's options (or Kelma's defaults, for Anki's default group); its number, or false. */
    private Object clone(String name, long from) {
        KelmaPreset made;
        if (from == DEFAULT_GROUP) {
            made = lookups.collection.createPreset(name, null);
        } else {
            Group group = group(from);
            if (group == null) {
                return false;
            }
            made = group.preset == null ? lookups.collection.createPreset(name, group.options)
                    : lookups.collection.clonePreset(group.preset.getId(), name);
        }
        return Ids.of(made.getId());
    }

    /** Today's counts by deck number, in deck order; a deck that doesn't exist is made, as Anki does. */
    private Map<String, Object> stats(List<Object> requested) {
        List<String> names = requested.stream().map(String::valueOf).toList();
        names.stream().filter(name -> deck(name) == null).forEach(lookups.collection::createDeck);
        Map<String, KelmaDeckCounts> counts = new LinkedHashMap<>();
        lookups.collection.deckCounts(names).forEach(deck -> counts.put(deck.getDeck(), deck));
        Map<String, Object> stats = new LinkedHashMap<>();
        lookups.collection.decks().stream().map(KelmaDeck::getName).filter(counts::containsKey).forEach(name -> {
            KelmaDeckCounts deck = counts.get(name);
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("deck_id", Ids.of(name));
            int parent = name.lastIndexOf("::");
            record.put("name", parent < 0 ? name : name.substring(parent + 2));
            record.put("new_count", deck.getNewCount());
            record.put("learn_count", deck.getLearningCount());
            record.put("review_count", deck.getReviewCount());
            record.put("total_in_deck", deck.getCardCount());
            stats.put(String.valueOf(Ids.of(name)), record);
        });
        return stats;
    }
}
