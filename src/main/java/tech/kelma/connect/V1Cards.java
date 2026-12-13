package tech.kelma.connect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaDeck;
import tech.kelma.plugin.KelmaNote;
import tech.kelma.plugin.KelmaPluginException;
import tech.kelma.plugin.KelmaRenderedCard;

/** API v1's cards: reading, searching, rendering, moving, suspending and flagging them. */
final class V1Cards {
    private final V1Context context;

    V1Cards(V1Context context) {
        this.context = context;
    }

    void registerInto(V1Api api) {
        V1Cards self = this;
        api.read("cards.get", params -> self.record(context.card(params.entityId("id")))).takes("id!");
        api.read("cards.getMany", self::getMany).takes("ids!");
        api.read("cards.search", self::search).takes("query!", "limit", "cursor", "sort");
        api.read("cards.render", params -> self.render(params.entityId("id"))).takes("id!");
        api.write("cards.move", self::move).takes("ids!", "deck!");
        api.write("cards.setSuspended", self::setSuspended).takes("ids!", "suspended!");
        api.write("cards.setFlags", self::setFlags).takes("ids!", "flag!");
    }

    Map<String, Object> record(KelmaCardInfo card) {
        return V1Records.card(context.ids, card, retention(card.getDeck(), new HashMap<>()));
    }

    /** The desired retention [deck] is studied with, read once per deck in [known]. */
    Double retention(String deck, Map<String, Double> known) {
        return known.computeIfAbsent(deck, name -> {
            try {
                return context.collection.deckOptions(name).getDesiredRetention();
            } catch (KelmaPluginException gone) {
                return null;
            }
        });
    }

    private Map<String, Object> getMany(V1Params params) {
        List<Long> ids = params.entityIds("ids");
        Map<Long, KelmaCardInfo> cards = context.lookups.cardsByNumber(ids);
        Map<String, Double> retention = new HashMap<>();
        return V1Context.each(ids, id -> {
            KelmaCardInfo card = found(cards, id);
            return V1Records.card(context.ids, card, retention(card.getDeck(), retention));
        });
    }

    static KelmaCardInfo found(Map<Long, KelmaCardInfo> cards, long id) {
        KelmaCardInfo card = cards.get(id);
        if (card == null) {
            throw V1Error.notFound("No card " + id + ".").with("id", String.valueOf(id));
        }
        return card;
    }

    private Map<String, Object> search(V1Params params) {
        String query = params.optionalText("query");
        if (query == null) {
            throw V1Params.missing("query", "a string");
        }
        int limit = (int) params.integer("limit", 100, 1, 1000);
        String cursor = params.has("cursor") ? params.text("cursor") : null;
        V1Sort sort = V1Sort.of(params, V1Sort.CARD_COLUMNS);
        String key = "cards.search " + context.session() + " " + query + " " + sort + " " + limit;
        Cursors.Page page = context.cursors.page(key, cursor, limit, () -> {
            List<Long> found;
            try {
                found = context.collection.searchCards(query);
            } catch (KelmaPluginException refused) {
                throw V1Error.invalidSearch(refused.getMessage());
            }
            if (sort == null) {
                return found.stream().map(context.ids::card).sorted().toList();
            }
            List<KelmaCardInfo> cards = new ArrayList<>(context.collection.cards(found));
            Map<String, KelmaNote> notes = context.lookups.notesByGuid(cards.stream().map(KelmaCardInfo::getNoteGuid)
                    .toList());
            cards.sort(sort.cards(context, notes));
            return cards.stream().map(card -> context.ids.card(card.getId())).toList();
        });
        List<Long> ids = page.continued() ? new ArrayList<>(context.lookups.cardsByNumber(page.ids()).keySet())
                : page.ids();
        return Cursors.idPage(ids, page.nextCursor());
    }

    private Map<String, Object> render(long id) {
        KelmaCardInfo card = context.card(id);
        KelmaRenderedCard rendered = context.collection.render(card.getId());
        if (rendered == null) {
            throw V1Error.notFound("No card " + id + ".").with("id", String.valueOf(id));
        }
        return rendered(id, rendered);
    }

    static Map<String, Object> rendered(long id, KelmaRenderedCard rendered) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cardId", String.valueOf(id));
        result.put("questionHtml", rendered.getQuestion());
        result.put("answerHtml", rendered.getAnswer());
        result.put("css", rendered.getCss());
        return result;
    }

    private Map<String, Object> move(V1Params params) {
        List<Long> ids = params.entityIds("ids");
        KelmaDeck deck = context.deck(params.reference("deck"));
        Map<Long, KelmaCardInfo> cards = context.lookups.cardsByNumber(ids);
        return V1Context.each(ids, id -> {
            KelmaCardInfo card = found(cards, id);
            if (card.getDeck().equals(deck.getName())) {
                return V1Context.ack(false);
            }
            context.collection.moveCards(List.of(card.getId()), deck.getName());
            return V1Context.ack(true);
        });
    }

    private Map<String, Object> setSuspended(V1Params params) {
        List<Long> ids = params.entityIds("ids");
        boolean suspended = params.bool("suspended", false);
        Map<Long, KelmaCardInfo> cards = context.lookups.cardsByNumber(ids);
        return V1Context.each(ids, id -> {
            KelmaCardInfo card = found(cards, id);
            if (card.getSuspended() == suspended) {
                return V1Context.ack(false);
            }
            context.collection.setSuspended(List.of(card.getId()), suspended);
            return V1Context.ack(true);
        });
    }

    private Map<String, Object> setFlags(V1Params params) {
        List<Long> ids = params.entityIds("ids");
        int flag = (int) params.requiredInteger("flag", 0, 7);
        Map<Long, KelmaCardInfo> cards = context.lookups.cardsByNumber(ids);
        return V1Context.each(ids, id -> {
            KelmaCardInfo card = found(cards, id);
            if (card.getFlag() == flag) {
                return V1Context.ack(false);
            }
            context.collection.setFlag(List.of(card.getId()), flag);
            return V1Context.ack(true);
        });
    }
}
