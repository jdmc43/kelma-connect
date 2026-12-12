# Compatibility

KelmaConnect 1.0 answers every action of Anki-Connect's legacy API and every method of its API v1 that applies
to Kelma Review (107 of 122 legacy actions and 87 of 96 v1 methods), as Anki-Connect's guides describe them
([legacy](https://github.com/FooSoft/anki-connect/blob/master/API_LEGACY.md),
[v1](https://github.com/FooSoft/anki-connect/blob/master/API_V1.md)). This page tracks the way there.

**Dropped** actions and methods are those that only make sense inside Anki. They answer as Anki-Connect does for
a name it doesn't know (`unsupported action`, or JSON-RPC's unknown method), and `apiReflect` and `api.describe`
don't list them. Where an action that stays carries Anki-only fields, such as ease in card information or Anki's
deck-option settings, the reply leaves those fields out.

The collection actions use Kelma Review's plugin collection API (Kelma Review PR #130) and Browse's Anki search
syntax (#131). Those not done yet answer `unsupported action`, as Anki-Connect does for an action it doesn't know.

Where KelmaConnect differs from Anki-Connect so far:
- **Numbers:** Kelma names a note by its guid and a deck by its name, so their numbers are derived from those (53
  bits, the same on every device). A card made on this device gets one too, as its own id doesn't fit in a
  JavaScript number.
- **`cardsInfo`:** no `factor` (ease; dropped). `question`, `answer`, `css` and `nextReviews` are empty until
  Kelma Review's plugin API part B renders cards and predicts intervals. `due` is the due day (days since 1970) for a
  review card, the due time in seconds for a learning card, and 0 for a new card. `fieldOrder` is the card's
  template number.
- **`notesInfo`:** `profile` is "Kelma" until accounts arrive with part B.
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
| Card | `suspend` | Needs the collection |  |
| Card | `unsuspend` | Needs the collection |  |
| Card | `suspended` | Needs the collection |  |
| Card | `areSuspended` | Yes | Yes |
| Card | `areDue` | Needs the collection |  |
| Card | `getIntervals` | Needs the collection |  |
| Card | `findCards` | Yes | Yes |
| Card | `cardsToNotes` | Needs the collection |  |
| Card | `cardsModTime` | Yes | Yes |
| Card | `cardsInfo` | Yes | Yes |
| Card | `forgetCards` | Needs the collection |  |
| Card | `relearnCards` | Needs the collection |  |
| Card | `answerCards` | Needs the collection |  |
| Card | `setDueDate` | Needs the collection |  |
| Deck | `deckNames` | Yes | Yes |
| Deck | `deckNamesAndIds` | Needs the collection |  |
| Deck | `getDecks` | Needs the collection |  |
| Deck | `createDeck` | Yes | Yes |
| Deck | `changeDeck` | Needs the collection |  |
| Deck | `deleteDecks` | Needs the collection |  |
| Deck | `getDeckConfig` | Needs the collection |  |
| Deck | `saveDeckConfig` | Needs the collection |  |
| Deck | `setDeckConfigId` | Needs the collection |  |
| Deck | `cloneDeckConfigId` | Needs the collection |  |
| Deck | `removeDeckConfigId` | Needs the collection |  |
| Deck | `getDeckStats` | Needs the collection |  |
| Deck | `deckNameFromId` | Needs the collection |  |
| Graphical | `guiBrowse` | Yes | Yes |
| Graphical | `guiSelectCard` | Needs the collection |  |
| Graphical | `guiSelectedNotes` | Needs the collection |  |
| Graphical | `guiAddCards` | Yes | Yes |
| Graphical | `guiEditNote` | Needs the collection |  |
| Graphical | `guiAddNoteSetData` | Needs the collection |  |
| Graphical | `guiCurrentCard` | Needs the collection |  |
| Graphical | `guiStartCardTimer` | Needs the collection |  |
| Graphical | `guiShowQuestion` | Needs the collection |  |
| Graphical | `guiShowAnswer` | Needs the collection |  |
| Graphical | `guiAnswerCard` | Needs the collection |  |
| Graphical | `guiUndo` | Needs the collection |  |
| Graphical | `guiDeckOverview` | Needs the collection |  |
| Graphical | `guiDeckBrowser` | Needs the collection |  |
| Graphical | `guiDeckReview` | Needs the collection |  |
| Graphical | `guiImportFile` | Needs the collection |  |
| Graphical | `guiExitAnki` | Needs the collection |  |
| Graphical | `guiCheckDatabase` | Dropped: Kelma has no Check Database |  |
| Graphical | `guiPlayAudio` | Needs the collection |  |
| Graphical | `guiSelectNote` | Needs the collection |  |
| Graphical | `guiReviewActive` | Needs the collection |  |
| Media | `storeMediaFile` | Yes | Yes |
| Media | `retrieveMediaFile` | Needs the collection |  |
| Media | `getMediaFilesNames` | Needs the collection |  |
| Media | `getMediaDirPath` | Dropped: Kelma keeps media in its own storage, not a folder to drop files into |  |
| Media | `deleteMediaFile` | Needs the collection |  |
| Miscellaneous | `requestPermission` | Yes | Yes |
| Miscellaneous | `version` | Yes | Yes |
| Miscellaneous | `apiReflect` | Yes |  |
| Miscellaneous | `sync` | Needs the collection |  |
| Miscellaneous | `getProfiles` | Needs the collection |  |
| Miscellaneous | `getActiveProfile` | Needs the collection |  |
| Miscellaneous | `loadProfile` | Needs the collection |  |
| Miscellaneous | `multi` | Yes |  |
| Miscellaneous | `exportPackage` | Needs the collection |  |
| Miscellaneous | `importPackage` | Needs the collection |  |
| Miscellaneous | `reloadCollection` | Dropped: rereads Anki's collection after another program changed it; Kelma's is never stale that way |  |
| Model | `modelNames` | Yes | Yes |
| Model | `modelNamesAndIds` | Needs the collection |  |
| Model | `findModelsById` | Needs the collection |  |
| Model | `findModelsByName` | Needs the collection |  |
| Model | `modelFieldNames` | Yes | Yes |
| Model | `modelFieldDescriptions` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldFonts` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldsOnTemplates` | Needs the collection |  |
| Model | `createModel` | Yes | Yes |
| Model | `modelTemplates` | Needs the collection |  |
| Model | `modelStyling` | Needs the collection |  |
| Model | `updateModelTemplates` | Needs the collection |  |
| Model | `updateModelStyling` | Needs the collection |  |
| Model | `findAndReplaceInModels` | Needs the collection |  |
| Model | `modelTemplateRename` | Needs the collection |  |
| Model | `modelTemplateReposition` | Needs the collection |  |
| Model | `modelTemplateAdd` | Needs the collection |  |
| Model | `modelTemplateRemove` | Needs the collection |  |
| Model | `modelFieldRename` | Needs the collection |  |
| Model | `modelFieldReposition` | Needs the collection |  |
| Model | `modelFieldAdd` | Needs the collection |  |
| Model | `modelFieldRemove` | Needs the collection |  |
| Model | `modelFieldSetFont` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldSetFontSize` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelFieldSetDescription` | Dropped: Anki editor settings that Kelma only carries through for export |  |
| Model | `modelNameFromId` | Needs the collection |  |
| Note | `addNote` | Yes | Yes |
| Note | `addNotes` | Needs the collection |  |
| Note | `canAddNotes` | Needs the collection |  |
| Note | `canAddNotesWithErrorDetail` | Needs the collection |  |
| Note | `updateNoteFields` | Yes | Yes |
| Note | `updateNote` | Needs the collection |  |
| Note | `updateNoteModel` | Dropped: Kelma can't move a note to another note type (dropped for 1.0) |  |
| Note | `updateNoteTags` | Needs the collection |  |
| Note | `getNoteTags` | Needs the collection |  |
| Note | `addTags` | Yes | Yes |
| Note | `removeTags` | Needs the collection |  |
| Note | `getTags` | Needs the collection |  |
| Note | `clearUnusedTags` | Dropped: Kelma's tags exist only on notes, so none can be unused |  |
| Note | `replaceTags` | Needs the collection |  |
| Note | `replaceTagsInAllNotes` | Needs the collection |  |
| Note | `findNotes` | Yes | Yes |
| Note | `notesInfo` | Yes | Yes |
| Note | `notesModTime` | Yes | Yes |
| Note | `deleteNotes` | Needs the collection |  |
| Note | `removeEmptyNotes` | Dropped: Kelma has no empty-cards tool |  |
| Note | `canAddNote` | Needs the collection |  |
| Note | `canAddNoteWithErrorDetail` | Needs the collection |  |
| Statistic | `getNumCardsReviewedToday` | Needs the collection |  |
| Statistic | `getNumCardsReviewedByDay` | Needs the collection |  |
| Statistic | `getCollectionStatsHTML` | Dropped: Anki's HTML statistics report; Kelma's statistics are its own |  |
| Statistic | `cardReviews` | Needs the collection |  |
| Statistic | `getReviewsOfCards` | Needs the collection |  |
| Statistic | `getLatestReviewID` | Needs the collection |  |
| Statistic | `insertReviews` | Needs the collection |  |

22 of 107 legacy actions; 15 dropped.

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
