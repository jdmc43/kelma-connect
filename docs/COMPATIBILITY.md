# Compatibility

KelmaConnect 1.0 answers every action of Anki-Connect's legacy API and every method of its API v1 that applies
to Kelma Review (107 of 122 legacy actions and 87 of 96 v1 methods), as Anki-Connect's guides describe them
([legacy](https://github.com/FooSoft/anki-connect/blob/master/API_LEGACY.md),
[v1](https://github.com/FooSoft/anki-connect/blob/master/API_V1.md)). This page tracks the way there.

**Dropped** actions and methods are those that only make sense inside Anki. They answer as Anki-Connect does for
a name it doesn't know (`unsupported action`, or JSON-RPC's unknown method), and `apiReflect` and `api.describe`
don't list them. Where an action that stays carries Anki-only fields, such as ease in card information or Anki's
deck-option settings, the reply leaves those fields out.

The collection actions use Kelma Review's plugin collection API (Kelma Review PRs #130 and #132 to #135) and
Browse's Anki search syntax (#131). Those not done yet answer `unsupported action`, as Anki-Connect does for an
action it doesn't know.

Where KelmaConnect differs from Anki-Connect so far:
- **Numbers:** Kelma names a note by its guid and a deck by its name, so their numbers are derived from those (53
  bits, the same on every device). A card made on this device gets one too, as its own id doesn't fit in a
  JavaScript number.
- **`cardsInfo`:** no `factor` (ease; dropped). `answer` is the question, `<hr id=answer>`, then what Kelma's
  reviewer shows below the question; `nextReviews` are the answer buttons' intervals in Anki's labels (`<1m`, `10m`,
  `4d`, `1.5mo`). `due` is the due day (days since 1970) for a review card, the due time in seconds for a learning
  card, and 0 for a new card. `fieldOrder` is the card's template number.
- **Review history:** `factor` is 0 in `cardReviews` rows (they are positional) and left out of
  `getReviewsOfCards`. Intervals of answers given in Kelma are 0 until KelmaSync fills them in; `getIntervals` then
  gives the card's own for its latest answer (days, or negative seconds for a learning step). `usn` is -1.
- **`areDue`:** a new card is due; any other is due once its due time has passed (Kelma's own timing).
- **`setDueDate`:** `"3-7"` picks a day in the range; a final `!` (set the interval too) is accepted, but Kelma only
  moves the due day.
- **Deck options groups:** a Kelma deck uses a preset or has options of its own. A preset is a group numbered from
  its id; a deck's own options are a group of one, numbered as the deck is, which no other deck can join and which
  can't be renamed or removed. `getDeckConfig` gives the settings Kelma has (`new.perDay`, `new.delays`,
  `new.bury`, `rev.perDay`, `rev.maxIvl`, `rev.bury`, `lapse.delays`, `maxTaken`, `autoplay`,
  `buryInterdayLearning`, `desiredRetention`); `saveDeckConfig` changes those and ignores Anki's others. Steps are
  whole minutes. `cloneDeckConfigId` without `cloneFrom` (or with Anki's default group, 1) starts from the options
  a new Kelma deck gets.
- **`getDeckStats`:** counts are today's, as Kelma's deck list shows them.
- **Note types:** changes go through Kelma's note type editor and its checks; notes' contents move with their
  fields. Kelma's editor doesn't add, remove or reorder card templates, so `modelTemplateAdd`,
  `modelTemplateRemove` and `modelTemplateReposition` aren't answered yet.
- **`getNumCardsReviewedToday`, `getNumCardsReviewedByDay`:** answers by the learner's study day; Reset Card and
  Set Due Date aren't answers.
- **Graphical actions** are carried out by Kelma's own screens. Anki's Card Browser is Kelma's Browse; its
  selection is one card. `guiEditNote` opens Browse with the note's first card selected, where Kelma edits notes.
  `guiDeckOverview` on a phone (which has no overview) studies the deck. `guiUndo` is the reviewer's Undo, which
  asks first when the learner chose so; elsewhere it answers false. `guiShowQuestion`, `guiShowAnswer` and
  `guiAnswerCard` return once the reviewer shows the result (or after two seconds). `guiCurrentCard` is
  `cardsInfo`'s record for the card, with `template` and `buttons` (always 1 to 4). `guiExitAnki` replies first,
  then quits Kelma Review.
- **Profiles** are Kelma's accounts on this device, named by the name they sign in with (and their server, when
  one name is on two servers). Each account has its own collection and plugins, so `loadProfile` replies, then
  switches, which stops KelmaConnect; it runs again if it's installed in that account. `sync` syncs as Sync does
  and replies once it's done.
- **Packages:** `exportPackage` writes an `.apkg` as Kelma's Export does, with media; `importPackage` imports as
  Kelma's Import does. A relative path is relative to your home folder (Kelma has no media folder to start from).
- **`deleteMediaFile`:** Kelma deletes a file it added that hasn't synced and no note uses. KelmaSync keeps media
  once it has synced, so deleting that (or a file a note uses) answers with the reason.
- **`notesInfo`:** `profile` is the open account's profile name, or null when Kelma is used without an account.
- **Media:** a file whose name the collection already uses for other content is stored under a new name, which the
  reply (and a note's reference) uses; Kelma doesn't overwrite media, so `deleteExisting: true` does the same.

**Used by asbplayer** marks the actions asbplayer calls, so they come first.

## Transport and protocol

| | Status |
|---|---|
| `http://127.0.0.1:8765`, settings `webBindAddress`, `webBindPort` | Yes |
| Legacy requests by POST, or GET with a JSON body | Yes |
| Versions 4 (bare result) to 6 (`result`/`error` envelope), decimal-string versions | Yes |
| `apiKey` in the body; `requestPermission` exempt | Yes |
| Browser origins: `webCorsOriginList`, `ignoreOriginList`, CORS on every reply, open preflight, 403 otherwise | Yes |
| Permission prompt | Yes: Kelma's dialog asks "Let another app use KelmaConnect?" (Allow, Not now, Never) and waits for the answer; Never puts the origin in `ignoreOriginList` |
| 128 MiB legacy bodies, 413 beyond | Yes |
| `multi`: in order, each item's own version and key, 16 levels | Yes |
| `apiLogPath` | Not yet |
| API v1 at `/api/v1` (JSON-RPC 2.0) | Not yet |
| A GET without a body | To check against Anki-Connect by a black-box test |

## Legacy actions

| Group | Action | Status | Used by asbplayer |
|---|---|---|---|
| Card | `getEaseFactors` | Dropped: Kelma schedules with FSRS only and has no ease |  |
| Card | `setEaseFactors` | Dropped: Kelma schedules with FSRS only and has no ease |  |
| Card | `setSpecificValueOfCard` | Dropped: writes Anki's raw card columns, which Kelma doesn't have |  |
| Card | `suspend` | Yes |  |
| Card | `unsuspend` | Yes |  |
| Card | `suspended` | Yes |  |
| Card | `areSuspended` | Yes | Yes |
| Card | `areDue` | Yes |  |
| Card | `getIntervals` | Yes |  |
| Card | `findCards` | Yes | Yes |
| Card | `cardsToNotes` | Yes |  |
| Card | `cardsModTime` | Yes | Yes |
| Card | `cardsInfo` | Yes | Yes |
| Card | `forgetCards` | Yes |  |
| Card | `relearnCards` | Yes |  |
| Card | `answerCards` | Yes |  |
| Card | `setDueDate` | Yes |  |
| Deck | `deckNames` | Yes | Yes |
| Deck | `deckNamesAndIds` | Yes |  |
| Deck | `getDecks` | Yes |  |
| Deck | `createDeck` | Yes | Yes |
| Deck | `changeDeck` | Yes |  |
| Deck | `deleteDecks` | Yes |  |
| Deck | `getDeckConfig` | Yes |  |
| Deck | `saveDeckConfig` | Yes |  |
| Deck | `setDeckConfigId` | Yes |  |
| Deck | `cloneDeckConfigId` | Yes |  |
| Deck | `removeDeckConfigId` | Yes |  |
| Deck | `getDeckStats` | Yes |  |
| Deck | `deckNameFromId` | Yes |  |
| Graphical | `guiBrowse` | Yes | Yes |
| Graphical | `guiSelectCard` | Yes |  |
| Graphical | `guiSelectedNotes` | Yes |  |
| Graphical | `guiAddCards` | Yes | Yes |
| Graphical | `guiEditNote` | Yes |  |
| Graphical | `guiAddNoteSetData` | Yes |  |
| Graphical | `guiCurrentCard` | Yes |  |
| Graphical | `guiStartCardTimer` | Yes |  |
| Graphical | `guiShowQuestion` | Yes |  |
| Graphical | `guiShowAnswer` | Yes |  |
| Graphical | `guiAnswerCard` | Yes |  |
| Graphical | `guiUndo` | Yes |  |
| Graphical | `guiDeckOverview` | Yes |  |
| Graphical | `guiDeckBrowser` | Yes |  |
| Graphical | `guiDeckReview` | Yes |  |
| Graphical | `guiImportFile` | Yes |  |
| Graphical | `guiExitAnki` | Yes |  |
| Graphical | `guiCheckDatabase` | Dropped: Kelma has no Check Database |  |
| Graphical | `guiPlayAudio` | Yes |  |
| Graphical | `guiSelectNote` | Yes |  |
| Graphical | `guiReviewActive` | Yes |  |
| Media | `storeMediaFile` | Yes | Yes |
| Media | `retrieveMediaFile` | Yes |  |
| Media | `getMediaFilesNames` | Yes |  |
| Media | `getMediaDirPath` | Dropped: Kelma keeps media in its own storage, not a folder to drop files into |  |
| Media | `deleteMediaFile` | Yes |  |
| Miscellaneous | `requestPermission` | Yes | Yes |
| Miscellaneous | `version` | Yes | Yes |
| Miscellaneous | `apiReflect` | Yes |  |
| Miscellaneous | `sync` | Yes |  |
| Miscellaneous | `getProfiles` | Yes |  |
| Miscellaneous | `getActiveProfile` | Yes |  |
| Miscellaneous | `loadProfile` | Yes |  |
| Miscellaneous | `multi` | Yes |  |
| Miscellaneous | `exportPackage` | Yes |  |
| Miscellaneous | `importPackage` | Yes |  |
| Miscellaneous | `reloadCollection` | Dropped: rereads Anki's collection after another program changed it; Kelma's is never stale that way |  |
| Model | `modelNames` | Yes | Yes |
| Model | `modelNamesAndIds` | Yes |  |
| Model | `findModelsById` | Yes |  |
| Model | `findModelsByName` | Yes |  |
| Model | `modelFieldNames` | Yes | Yes |
| Model | `modelFieldDescriptions` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldFonts` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldsOnTemplates` | Yes |  |
| Model | `createModel` | Yes | Yes |
| Model | `modelTemplates` | Yes |  |
| Model | `modelStyling` | Yes |  |
| Model | `updateModelTemplates` | Yes |  |
| Model | `updateModelStyling` | Yes |  |
| Model | `findAndReplaceInModels` | Yes |  |
| Model | `modelTemplateRename` | Yes |  |
| Model | `modelTemplateReposition` | Not yet | Kelma's note type editor doesn't add, remove or reorder card templates |
| Model | `modelTemplateAdd` | Not yet | Kelma's note type editor doesn't add, remove or reorder card templates |
| Model | `modelTemplateRemove` | Not yet | Kelma's note type editor doesn't add, remove or reorder card templates |
| Model | `modelFieldRename` | Yes |  |
| Model | `modelFieldReposition` | Yes |  |
| Model | `modelFieldAdd` | Yes |  |
| Model | `modelFieldRemove` | Yes |  |
| Model | `modelFieldSetFont` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldSetFontSize` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldSetDescription` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelNameFromId` | Yes |  |
| Note | `addNote` | Yes | Yes |
| Note | `addNotes` | Yes |  |
| Note | `canAddNotes` | Yes |  |
| Note | `canAddNotesWithErrorDetail` | Yes |  |
| Note | `updateNoteFields` | Yes | Yes |
| Note | `updateNote` | Yes |  |
| Note | `updateNoteModel` | Dropped: Kelma can't move a note to another note type (dropped for 1.0) |  |
| Note | `updateNoteTags` | Yes |  |
| Note | `getNoteTags` | Yes |  |
| Note | `addTags` | Yes | Yes |
| Note | `removeTags` | Yes |  |
| Note | `getTags` | Yes |  |
| Note | `clearUnusedTags` | Dropped: Kelma's tags exist only on notes, so none can be unused |  |
| Note | `replaceTags` | Yes |  |
| Note | `replaceTagsInAllNotes` | Yes |  |
| Note | `findNotes` | Yes | Yes |
| Note | `notesInfo` | Yes | Yes |
| Note | `notesModTime` | Yes | Yes |
| Note | `deleteNotes` | Yes |  |
| Note | `removeEmptyNotes` | Dropped: Kelma has no empty-cards tool |  |
| Note | `canAddNote` | Yes |  |
| Note | `canAddNoteWithErrorDetail` | Yes |  |
| Statistic | `getNumCardsReviewedToday` | Yes |  |
| Statistic | `getNumCardsReviewedByDay` | Yes |  |
| Statistic | `getCollectionStatsHTML` | Dropped: Anki's HTML statistics report; Kelma's statistics are its own |  |
| Statistic | `cardReviews` | Yes |  |
| Statistic | `getReviewsOfCards` | Yes |  |
| Statistic | `getLatestReviewID` | Yes |  |
| Statistic | `insertReviews` | Needs the collection |  |

103 of 107 legacy actions; 15 dropped.

## API v1 methods

| Group | Method | Status |
|---|---|---|
| Discovery and ordered execution | `api.describe` | Not yet |
| Discovery and ordered execution | `api.execute` | Not yet |
| Access permissions | `access.requestPermission` | Not yet |
| Profiles | `profiles.list` | Not yet |
| Profiles | `profiles.getActive` | Not yet |
| Profiles | `profiles.switch` | Not yet |
| Collection lifecycle | `collection.get` | Not yet |
| Collection lifecycle | `collection.sync` | Not yet |
| Collection lifecycle | `collection.refresh` | Dropped: rereads Anki's collection after another program changed it; Kelma's is never stale that way |
| Collection lifecycle | `collection.checkIntegrity` | Dropped: Kelma has no Check Database |
| Collection lifecycle | `collection.undo` | Not yet |
| Notes | `notes.get` | Not yet |
| Notes | `notes.getMany` | Not yet |
| Notes | `notes.search` | Not yet |
| Notes | `notes.validate` | Not yet |
| Notes | `notes.validateMany` | Not yet |
| Notes | `notes.create` | Not yet |
| Notes | `notes.createMany` | Not yet |
| Notes | `notes.update` | Not yet |
| Notes | `notes.delete` | Not yet |
| Notes | `notes.planConversion` | Dropped: Kelma can't move a note to another note type (dropped for 1.0) |
| Notes | `notes.convert` | Dropped: Kelma can't move a note to another note type (dropped for 1.0) |
| Notes | `notes.findEmpty` | Dropped: Kelma has no empty-cards tool |
| Tags | `tags.list` | Not yet |
| Tags | `tags.add` | Not yet |
| Tags | `tags.remove` | Not yet |
| Tags | `tags.replace` | Not yet |
| Tags | `tags.deleteUnused` | Dropped: Kelma's tags exist only on notes, so none can be unused |
| Cards | `cards.get` | Not yet |
| Cards | `cards.getMany` | Not yet |
| Cards | `cards.search` | Not yet |
| Cards | `cards.render` | Not yet |
| Cards | `cards.move` | Not yet |
| Cards | `cards.setSuspended` | Not yet |
| Cards | `cards.setFlags` | Not yet |
| Scheduling | `scheduling.get` | Not yet |
| Scheduling | `scheduling.getQueue` | Not yet |
| Scheduling | `scheduling.predict` | Not yet |
| Scheduling | `scheduling.getDue` | Not yet |
| Scheduling | `scheduling.answer` | Not yet |
| Scheduling | `scheduling.answerMany` | Not yet |
| Scheduling | `scheduling.repositionNewCards` | Not yet |
| Scheduling | `scheduling.reset` | Not yet |
| Scheduling | `scheduling.setDueDate` | Not yet |
| Decks | `decks.list` | Not yet |
| Decks | `decks.get` | Not yet |
| Decks | `decks.create` | Not yet |
| Decks | `decks.update` | Not yet |
| Decks | `decks.delete` | Not yet |
| Decks | `decks.getCounts` | Not yet |
| Deck presets | `deckPresets.list` | Not yet |
| Deck presets | `deckPresets.get` | Not yet |
| Deck presets | `deckPresets.create` | Not yet |
| Deck presets | `deckPresets.update` | Not yet |
| Deck presets | `deckPresets.assign` | Not yet |
| Deck presets | `deckPresets.delete` | Not yet |
| Note types | `noteTypes.list` | Not yet |
| Note types | `noteTypes.get` | Not yet |
| Note types | `noteTypes.create` | Not yet |
| Note types | `noteTypes.update` | Not yet |
| Note types | `noteTypes.editStructure` | Not yet |
| Note types | `noteTypes.getTemplateUsage` | Not yet |
| Note types | `noteTypes.replaceText` | Not yet |
| Note types | `noteTypes.deleteUnused` | Not yet |
| Media | `media.store` | Not yet |
| Media | `media.get` | Not yet |
| Media | `media.list` | Not yet |
| Media | `media.delete` | Not yet |
| Media | `media.getDirectory` | Dropped: Kelma keeps media in its own storage, not a folder to drop files into |
| Review history | `reviews.list` | Not yet |
| Review history | `reviews.getLatestId` | Not yet |
| Statistics | `statistics.getToday` | Not yet |
| Statistics | `statistics.getReviewDays` | Not yet |
| Statistics | `statistics.getSummary` | Not yet |
| Statistics | `statistics.getHtml` | Dropped: Anki's HTML statistics report; Kelma's statistics are its own |
| Package import and export | `packages.import` | Not yet |
| Package import and export | `packages.export` | Not yet |
| Browser | `browser.open` | Not yet |
| Browser | `browser.getSelection` | Not yet |
| Browser | `browser.select` | Not yet |
| Editors | `editors.openNote` | Not yet |
| Editors | `editors.openAdd` | Not yet |
| Editors | `editors.updateDraft` | Not yet |
| Reviewer | `reviewer.get` | Not yet |
| Reviewer | `reviewer.startTimer` | Not yet |
| Reviewer | `reviewer.showQuestion` | Not yet |
| Reviewer | `reviewer.showAnswer` | Not yet |
| Reviewer | `reviewer.answer` | Not yet |
| Reviewer | `reviewer.playAudio` | Not yet |
| Application | `application.navigate` | Not yet |
| Application | `application.importFile` | Not yet |
| Application | `application.exit` | Not yet |
| Advanced writes | `advanced.cards.update` | Dropped: writes Anki's raw card columns, which Kelma doesn't have |
| Advanced writes | `advanced.reviews.import` | Not yet |
| Operation tracking | `operations.get` | Not yet |
| Operation tracking | `operations.cancel` | Not yet |

0 of 87 v1 methods; 9 dropped.
