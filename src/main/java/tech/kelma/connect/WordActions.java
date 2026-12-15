package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kelma.plugin.KelmaCollection;
import tech.kelma.plugin.KelmaUserLemma;
import tech.kelma.plugin.KelmaWordCard;
import tech.kelma.plugin.KelmaWordForm;
import tech.kelma.plugin.KelmaWordLink;
import tech.kelma.plugin.KelmaWordMark;
import tech.kelma.plugin.KelmaWordMeaning;
import tech.kelma.plugin.KelmaWordOperation;
import tech.kelma.plugin.KelmaWordResult;
import tech.kelma.plugin.KelmaWords;

/**
 * Kelma's words (not Anki-Connect's): the learner's words as Kelma Review keeps them, so the Kelma Language Learning
 * Extension shows and changes the same words as Kelma Review's Words view and KelmaSync. Notes and cards are numbered
 * as every other action numbers them. Needs Kelma Review 1.0.35 or later.
 * <ul>
 *   <li>{@code kelmaWordLanguages}: the languages with words (lexicon codes);</li>
 *   <li>{@code kelmaWords} {@code {language}}: marks, links, corrections, own words, meanings, the linked notes'
 *       cards, in KelmaSync's shape ({@code /v2/words/data});</li>
 *   <li>{@code kelmaWordOperations} {@code {operations}}: KelmaSync's word operations; each one's result.</li>
 * </ul>
 */
final class WordActions {
    private final Lookups lookups;
    private final KelmaCollection collection;

    WordActions(Lookups lookups) {
        this.lookups = lookups;
        this.collection = lookups.collection;
    }

    void registerInto(LegacyApi api) {
        api.register("kelmaWordLanguages", (params, call) -> words(() -> collection.wordLanguages()));
        api.register("kelmaWords", (params, call) -> words(() -> data(params.text("language"))));
        api.register("kelmaWordOperations", (params, call) -> words(() -> operations(params.raw("operations"))));
    }

    /** An older Kelma Review has no words for plugins: said plainly, not as a crash. */
    private static Object words(java.util.function.Supplier<Object> action) {
        try {
            return Lookups.kelma(action);
        } catch (AbstractMethodError | NoSuchMethodError older) {
            throw new ActionError("words need Kelma Review 1.0.35 or later");
        }
    }

    private Map<String, Object> data(String language) {
        KelmaWords words = collection.words(language);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("language", words.getLanguage());
        out.put("marks", words.getMarks().stream().map(WordActions::mark).toList());
        out.put("links", words.getLinks().stream().map(this::link).toList());
        out.put("forms", words.getForms().stream().map(WordActions::form).toList());
        out.put("userLemmas", words.getUserLemmas().stream().map(WordActions::userLemma).toList());
        out.put("meanings", words.getMeanings().stream().map(WordActions::meaning).toList());
        out.put("cards", words.getCards().stream().map(this::card).toList());
        return out;
    }

    private static Map<String, Object> mark(KelmaWordMark mark) {
        return Map.of("lemma", mark.getLemma(), "state", mark.getState(), "at", mark.getAtMillis());
    }

    private Map<String, Object> link(KelmaWordLink link) {
        return Map.of("lemma", link.getLemma(), "note", String.valueOf(lookups.ids.note(link.getNoteGuid())),
                "how", link.getHow(), "at", link.getAtMillis());
    }

    private static Map<String, Object> form(KelmaWordForm form) {
        return Map.of("form", form.getForm(), "lemma", form.getLemma(), "action", form.getAction());
    }

    private static Map<String, Object> userLemma(KelmaUserLemma lemma) {
        return Map.of("lemma", lemma.getLemma(), "headword", lemma.getHeadword(), "pos", lemma.getPos(), "forms", lemma.getForms());
    }

    private static Map<String, Object> meaning(KelmaWordMeaning meaning) {
        return Map.of("lemma", meaning.getLemma(), "meaning", meaning.getMeaning(), "source", meaning.getSource());
    }

    private Map<String, Object> card(KelmaWordCard card) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("note", String.valueOf(lookups.ids.note(card.getNoteGuid())));
        out.put("card", lookups.ids.card(card.getCardId()));
        out.put("ord", card.getTemplate());
        out.put("phase", card.getPhase());
        out.put("scheduledDays", card.getScheduledDays());
        out.put("suspended", card.getSuspended());
        out.put("lastReview", card.getLastReviewMillis());
        return out;
    }

    private List<Map<String, Object>> operations(Object raw) {
        if (!(raw instanceof List<?> list)) throw new ActionError("operations must be a list");
        List<KelmaWordOperation> operations = new ArrayList<>();
        for (Object item : list) {
            Params op = Params.of(item);
            String note = op.optionalText("note");
            String guid = note == null || note.isBlank() ? null : lookups.ids.noteGuid(parseNote(note), () -> collection.searchNotes(""));
            if (note != null && !note.isBlank() && guid == null) throw new ActionError("note was not found");
            Object at = op.raw("at");
            Object forms = op.raw("forms");
            operations.add(new KelmaWordOperation(
                    op.text("id"), op.text("op"), op.text("language"), op.text("lemma"), op.optionalText("state"),
                    at instanceof Number number ? number.longValue() : null, guid, op.optionalText("how"),
                    op.optionalText("form"), op.optionalText("headword"), op.optionalText("pos"),
                    forms instanceof List<?> values ? values.stream().map(String::valueOf).toList() : null,
                    op.optionalText("meaning"), op.optionalText("source")));
        }
        List<Map<String, Object>> results = new ArrayList<>();
        for (KelmaWordResult result : collection.wordOperations(operations)) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", result.getId());
            out.put("applied", result.getRecorded());
            if (!result.getError().isEmpty()) out.put("error", result.getError());
            results.add(out);
        }
        return results;
    }

    private static long parseNote(String note) {
        try {
            return Long.parseLong(note.trim());
        } catch (NumberFormatException notANumber) {
            throw new ActionError("note must be a note's number");
        }
    }
}
