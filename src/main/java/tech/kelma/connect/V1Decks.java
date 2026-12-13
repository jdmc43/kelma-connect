package tech.kelma.connect;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import tech.kelma.connect.OptionGroups.Group;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaDeckCounts;
import tech.kelma.plugin.KelmaDeckOptions;
import tech.kelma.plugin.KelmaPreset;

/**
 * API v1's decks and deck presets. Kelma has only normal decks. A deck's own options show as a preset of their own
 * ({@link OptionGroups}): it can be read and changed, and given back to its deck, but not shared or deleted.
 */
final class V1Decks {
    private final V1Context context;
    private final OptionGroups groups;

    V1Decks(V1Context context) {
        this.context = context;
        this.groups = new OptionGroups(context.collection);
    }

    void registerInto(V1Api api) {
        api.read("decks.list", params -> context.collection.decks().stream()
                .sorted(Comparator.comparing(KelmaDeck::getName)).map(V1Records::deck).toList());
        api.read("decks.get", params -> V1Records.deck(context.deck(params.reference("deck")))).takes("deck!");
        api.write("decks.create", params -> create(params.text("name"))).takes("name!");
        api.write("decks.update", this::rename).takes("deck!", "name!");
        api.write("decks.delete", this::delete).takes("decks!", "deleteCards!");
        api.read("decks.getCounts", this::counts).takes("deck!", "includeChildren");
        api.read("deckPresets.list", params -> groups.all().stream()
                .map(group -> V1Records.summary(group.id(), group.name())).toList());
        api.read("deckPresets.get", params -> V1Records.preset(group(params.reference("preset")))).takes("preset!");
        api.write("deckPresets.create", this::createPreset).takes("name!", "cloneFrom");
        api.operation("deckPresets.update", this::updatePreset).takes("preset!", "name", "settings", "rescheduleFsrs");
        api.operation("deckPresets.assign", this::assign).takes("decks!", "preset!", "rescheduleFsrs");
        api.operation("deckPresets.delete", this::deletePreset).takes("preset!", "replacement");
    }

    private Map<String, Object> create(String name) {
        KelmaDeck existing = groups.deck(name);
        if (existing != null && !existing.getName().equals(name)) {
            throw V1Error.conflict("There is a deck named " + existing.getName() + ".");
        }
        if (existing == null) {
            context.collection.createDeck(name);
        }
        return V1Records.deck(context.deck(new V1Params.Reference(null, name)));
    }

    /** Renames a deck and its subdecks. Kelma Review gives plugins this from 1.0.34. */
    private Map<String, Object> rename(V1Params params) {
        KelmaDeck deck = context.deck(params.reference("deck"));
        String name = params.text("name");
        KelmaDeck other = groups.deck(name);
        if (other != null && !other.getName().equals(deck.getName())) {
            throw V1Error.conflict("There is a deck named " + other.getName() + ".");
        }
        if (!name.equals(deck.getName())) {
            try {
                context.collection.renameDeck(deck.getName(), name);
            } catch (LinkageError older) {
                throw V1Error.unsupported("Renaming decks needs a newer Kelma Review.");
            }
        }
        return V1Records.deck(context.deck(new V1Params.Reference(null, name)));
    }

    private Map<String, Object> delete(V1Params params) {
        if (!Boolean.TRUE.equals(params.raw("deleteCards"))) {
            throw V1Params.missing("deleteCards", "true: deleting a deck deletes its cards");
        }
        List<Object> decks = params.list("decks");
        List<V1Params.Reference> references = params.references("decks");
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < decks.size(); i++) {
            V1Params.Reference reference = references.get(i);
            items.add(V1Context.item(i, () -> {
                KelmaDeck deck = context.deck(reference);
                context.collection.deleteDeck(deck.getName());
                return V1Context.ack(true);
            }));
        }
        return V1Context.items(items);
    }

    /** Today's counts, as the deck list shows them; without subdecks, the subdecks' counts are taken away. */
    private Map<String, Object> counts(V1Params params) {
        KelmaDeck deck = context.deck(params.reference("deck"));
        boolean children = params.bool("includeChildren", true);
        String name = deck.getName();
        List<String> names = new ArrayList<>(List.of(name));
        if (!children) {
            context.collection.decks().stream().map(KelmaDeck::getName)
                    .filter(each -> each.startsWith(name + "::") && !each.substring(name.length() + 2).contains("::"))
                    .forEach(names::add);
        }
        List<KelmaDeckCounts> counts = context.collection.deckCounts(names);
        int[] totals = new int[4];
        for (KelmaDeckCounts each : counts) {
            int sign = each.getDeck().equals(name) ? 1 : -1;
            totals[0] += sign * each.getNewCount();
            totals[1] += sign * each.getLearningCount();
            totals[2] += sign * each.getReviewCount();
            totals[3] += sign * each.getCardCount();
        }
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("deckId", String.valueOf(Ids.of(name)));
        result.put("new", Math.max(0, totals[0]));
        result.put("learning", Math.max(0, totals[1]));
        result.put("review", Math.max(0, totals[2]));
        result.put("total", Math.max(0, totals[3]));
        return result;
    }

    private Group group(V1Params.Reference reference) {
        if (reference.id() != null) {
            Group group = groups.find(reference.id());
            if (group == null) {
                throw V1Error.notFound("No deck preset " + reference + ".");
            }
            return group;
        }
        return groups.all().stream().filter(group -> group.name().equals(reference.name())).findFirst()
                .orElseThrow(() -> V1Error.notFound("No deck preset " + reference + "."));
    }

    private Map<String, Object> createPreset(V1Params params) {
        String name = params.text("name");
        if (context.collection.presets().stream().anyMatch(preset -> preset.getName().equalsIgnoreCase(name))) {
            throw V1Error.conflict("There is a deck preset named " + name + ".");
        }
        Group from = params.has("cloneFrom") ? group(params.reference("cloneFrom")) : null;
        KelmaPreset made;
        if (from == null) {
            made = context.collection.createPreset(name, null);
        } else if (from.preset() == null) {
            made = context.collection.createPreset(name, from.options());
        } else {
            made = context.collection.clonePreset(from.preset().getId(), name);
        }
        return V1Records.preset(Group.of(made));
    }

    private Supplier<Object> updatePreset(V1Params params) {
        Group group = group(params.reference("preset"));
        if (!params.has("name") && !params.has("settings")) {
            throw V1Error.invalidParams("Give name or settings.").with("pointer", "/name");
        }
        String name = params.has("name") ? params.text("name") : null;
        Map<String, Object> patch = params.has("settings") ? params.object("settings") : Map.of();
        if (params.has("settings") && patch.isEmpty()) {
            throw V1Error.invalidParams("The settings patch is empty.").with("pointer", "/settings");
        }
        V1PresetSettings.check(patch);
        params.bool("rescheduleFsrs", false);
        KelmaDeckOptions options = V1PresetSettings.patched(group.options(), patch);
        return () -> {
            boolean renamed = name != null && !name.equals(group.name());
            if (group.preset() == null) {
                if (renamed) {
                    throw V1Error.validationFailed("A deck's own options are named as the deck; rename the deck.");
                }
                context.collection.saveDeckOptions(group.deck(), options);
                return V1Records.preset(groups.ofDeck(group.deck()));
            }
            if (renamed && context.collection.presets().stream().anyMatch(preset ->
                    !preset.getId().equals(group.preset().getId()) && preset.getName().equalsIgnoreCase(name))) {
                throw V1Error.validationFailed("There is a deck preset named " + name + ".");
            }
            if (!patch.isEmpty()) {
                context.collection.updatePreset(group.preset().getId(), options);
            }
            if (renamed) {
                context.collection.renamePreset(group.preset().getId(), name);
            }
            return V1Records.preset(groups.find(group.id()));
        };
    }

    private Supplier<Object> assign(V1Params params) {
        List<V1Params.Reference> decks = params.references("decks");
        Group group = group(params.reference("preset"));
        params.bool("rescheduleFsrs", false);
        return () -> {
            List<Map<String, Object>> items = new ArrayList<>();
            for (int i = 0; i < decks.size(); i++) {
                V1Params.Reference reference = decks.get(i);
                items.add(V1Context.item(i, () -> {
                    KelmaDeck deck = context.deck(reference);
                    if (group.preset() == null && !group.deck().equals(deck.getName())) {
                        throw V1Error.invalidState("These are " + group.deck() + "'s own options; make a preset "
                                + "from them with deckPresets.create to share them.");
                    }
                    if (OptionGroups.idOf(deck) == group.id()) {
                        return V1Context.ack(false);
                    }
                    context.collection.assignPreset(deck.getName(),
                            group.preset() == null ? null : group.preset().getId());
                    return V1Context.ack(true);
                }));
            }
            return V1Context.items(items);
        };
    }

    /** Deletes a preset, after moving the decks that use it to [replacement]. */
    private Supplier<Object> deletePreset(V1Params params) {
        Group group = group(params.reference("preset"));
        Group replacement = params.has("replacement") ? group(params.reference("replacement")) : null;
        if (group.preset() == null) {
            throw V1Error.conflict("These are " + group.deck() + "'s own options, not a preset.");
        }
        List<String> users = group.preset().getDecks();
        if (!users.isEmpty() && replacement == null) {
            throw V1Error.conflict(users.size() + " decks use this preset; give a replacement.")
                    .with("decks", users);
        }
        if (replacement != null && replacement.id() == group.id()) {
            throw V1Error.conflict("A preset can't replace itself.");
        }
        if (replacement != null && replacement.preset() == null
                && users.stream().anyMatch(deck -> !deck.equals(replacement.deck()))) {
            throw V1Error.conflict("These are " + replacement.deck() + "'s own options; only it can use them.");
        }
        return () -> {
            String to = replacement == null || replacement.preset() == null ? null : replacement.preset().getId();
            users.forEach(deck -> context.collection.assignPreset(deck, to));
            context.collection.deletePreset(group.preset().getId());
            return V1Context.ack(true);
        };
    }
}
