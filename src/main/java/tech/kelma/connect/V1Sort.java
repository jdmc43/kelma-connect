package tech.kelma.connect;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import tech.kelma.plugin.KelmaCardInfo;
import tech.kelma.plugin.KelmaNote;

/**
 * A search's {@code sort}: a Browse column and a direction. Kelma sorts by the columns it has; ties keep id order.
 */
record V1Sort(String column, boolean descending) {
    static final List<String> NOTE_COLUMNS = List.of("noteFld", "noteMod", "note", "noteTags");
    static final List<String> CARD_COLUMNS = List.of("noteFld", "cardDue", "cardMod", "deck", "cardIvl",
            "cardReps", "cardLapses", "template", "note");

    /** The sort asked for, or null for id order. */
    static V1Sort of(V1Params params, List<String> columns) {
        if (!params.has("sort")) {
            return null;
        }
        V1Params sort = V1Params.nested(params.raw("sort"), "sort", "column", "direction");
        String column = sort.text("column");
        String direction = sort.text("direction");
        if (!columns.contains(column)) {
            throw V1Error.invalidParams("Kelma sorts by " + String.join(", ", columns) + ".")
                    .with("pointer", "/sort/column");
        }
        if (!direction.equals("ascending") && !direction.equals("descending")) {
            throw V1Params.missing("sort/direction", "\"ascending\" or \"descending\"");
        }
        return new V1Sort(column, direction.equals("descending"));
    }

    Comparator<KelmaNote> notes(V1Context context) {
        Map<Long, String> types = context.lookups.modelNames();
        Comparator<KelmaNote> order = switch (column) {
            case "noteMod" -> Comparator.comparingLong(KelmaNote::getModifiedAtMillis);
            case "note" -> Comparator.comparing(note -> types.getOrDefault(note.getNoteTypeId(), ""),
                    String.CASE_INSENSITIVE_ORDER);
            case "noteTags" -> Comparator.comparing(note -> String.join(" ", note.getTags()),
                    String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(V1Sort::firstField);
        };
        return directed(order).thenComparingLong(note -> context.ids.note(note.getGuid()));
    }

    Comparator<KelmaCardInfo> cards(V1Context context, Map<String, KelmaNote> notes) {
        Map<Long, String> types = context.lookups.modelNames();
        Function<KelmaCardInfo, KelmaNote> note = card -> notes.get(card.getNoteGuid());
        Comparator<KelmaCardInfo> order = switch (column) {
            case "cardDue" -> Comparator.comparing(V1Sort::due);
            case "cardMod" -> Comparator.comparingLong(KelmaCardInfo::getModifiedAtMillis);
            case "deck" -> Comparator.comparing(KelmaCardInfo::getDeck, String.CASE_INSENSITIVE_ORDER);
            case "cardIvl" -> Comparator.comparingInt(KelmaCardInfo::getIntervalDays);
            case "cardReps" -> Comparator.comparingInt(KelmaCardInfo::getReviews);
            case "cardLapses" -> Comparator.comparingInt(KelmaCardInfo::getLapses);
            case "template" -> Comparator.comparingInt(KelmaCardInfo::getTemplate);
            case "note" -> Comparator.comparing(card -> note.apply(card) == null ? ""
                    : types.getOrDefault(note.apply(card).getNoteTypeId(), ""), String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(card -> note.apply(card) == null ? "" : firstField(note.apply(card)));
        };
        return directed(order).thenComparingLong(card -> context.ids.card(card.getId()));
    }

    private <T> Comparator<T> directed(Comparator<T> order) {
        return descending ? order.reversed() : order;
    }

    private static String firstField(KelmaNote note) {
        return NoteInput.plain(note.getFields().values().stream().findFirst().orElse("")).toLowerCase();
    }

    /** New cards (no due time) after the rest, as Browse lists them. */
    private static Long due(KelmaCardInfo card) {
        return "new".equals(card.getPhase()) || card.getDueAtMillis() == null ? Long.MAX_VALUE : card.getDueAtMillis();
    }
}
