# Compatibility

KelmaConnect 1.0 answers every action of Anki-Connect's legacy API and every method of its API v1, as their
guides describe them ([legacy](https://github.com/FooSoft/anki-connect/blob/master/API_LEGACY.md),
[v1](https://github.com/FooSoft/anki-connect/blob/master/API_V1.md)). This page tracks the way there.

Most actions read or change the collection. Kelma Review's plugin API doesn't give plugins the collection yet;
until it does, those actions answer `unsupported action`, as Anki-Connect does for an action it doesn't know, and
`apiReflect` lists only what works.

**Used by asbplayer** marks the actions asbplayer calls, so they come first.

## Transport and protocol

| | Status |
|---|---|
| `http://127.0.0.1:8765`, settings `webBindAddress`, `webBindPort` | Yes |
| Legacy requests by POST, or GET with a JSON body | Yes |
| Versions 4 (bare result) to 6 (`result`/`error` envelope), decimal-string versions | Yes |
| `apiKey` in the body; `requestPermission` exempt | Yes |
| Browser origins: `webCorsOriginList`, `ignoreOriginList`, CORS on every reply, open preflight, 403 otherwise | Yes |
| Permission prompt | Differs: Kelma Review plugins can't show a dialog yet. The origin waits; the learner allows it with **KelmaConnect: allow the app that asked** (Cmd/Ctrl+K) |
| 128 MiB legacy bodies, 413 beyond | Yes |
| `multi`: in order, each item's own version and key, 16 levels | Yes |
| `apiLogPath` | Not yet |
| API v1 at `/api/v1` (JSON-RPC 2.0) | Not yet |
| A GET without a body | To check against Anki-Connect by a black-box test |

## Legacy actions

| Group | Action | Status | Used by asbplayer |
|---|---|---|---|
| Card | `getEaseFactors` | Needs the collection |  |
| Card | `setEaseFactors` | Needs the collection |  |
| Card | `setSpecificValueOfCard` | Needs the collection |  |
| Card | `suspend` | Needs the collection |  |
| Card | `unsuspend` | Needs the collection |  |
| Card | `suspended` | Needs the collection |  |
| Card | `areSuspended` | Needs the collection | Yes |
| Card | `areDue` | Needs the collection |  |
| Card | `getIntervals` | Needs the collection |  |
| Card | `findCards` | Needs the collection | Yes |
| Card | `cardsToNotes` | Needs the collection |  |
| Card | `cardsModTime` | Needs the collection | Yes |
| Card | `cardsInfo` | Needs the collection | Yes |
| Card | `forgetCards` | Needs the collection |  |
| Card | `relearnCards` | Needs the collection |  |
| Card | `answerCards` | Needs the collection |  |
| Card | `setDueDate` | Needs the collection |  |
| Deck | `deckNames` | Needs the collection | Yes |
| Deck | `deckNamesAndIds` | Needs the collection |  |
| Deck | `getDecks` | Needs the collection |  |
| Deck | `createDeck` | Needs the collection | Yes |
| Deck | `changeDeck` | Needs the collection |  |
| Deck | `deleteDecks` | Needs the collection |  |
| Deck | `getDeckConfig` | Needs the collection |  |
| Deck | `saveDeckConfig` | Needs the collection |  |
| Deck | `setDeckConfigId` | Needs the collection |  |
| Deck | `cloneDeckConfigId` | Needs the collection |  |
| Deck | `removeDeckConfigId` | Needs the collection |  |
| Deck | `getDeckStats` | Needs the collection |  |
| Deck | `deckNameFromId` | Needs the collection |  |
| Graphical | `guiBrowse` | Needs the collection | Yes |
| Graphical | `guiSelectCard` | Needs the collection |  |
| Graphical | `guiSelectedNotes` | Needs the collection |  |
| Graphical | `guiAddCards` | Needs the collection | Yes |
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
| Graphical | `guiCheckDatabase` | Needs the collection |  |
| Graphical | `guiPlayAudio` | Needs the collection |  |
| Graphical | `guiSelectNote` | Needs the collection |  |
| Graphical | `guiReviewActive` | Needs the collection |  |
| Media | `storeMediaFile` | Needs the collection | Yes |
| Media | `retrieveMediaFile` | Needs the collection |  |
| Media | `getMediaFilesNames` | Needs the collection |  |
| Media | `getMediaDirPath` | Needs the collection |  |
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
| Miscellaneous | `reloadCollection` | Needs the collection |  |
| Model | `modelNames` | Needs the collection | Yes |
| Model | `modelNamesAndIds` | Needs the collection |  |
| Model | `findModelsById` | Needs the collection |  |
| Model | `findModelsByName` | Needs the collection |  |
| Model | `modelFieldNames` | Needs the collection | Yes |
| Model | `modelFieldDescriptions` | Needs the collection |  |
| Model | `modelFieldFonts` | Needs the collection |  |
| Model | `modelFieldsOnTemplates` | Needs the collection |  |
| Model | `createModel` | Needs the collection | Yes |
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
| Model | `modelFieldSetFont` | Needs the collection |  |
| Model | `modelFieldSetFontSize` | Needs the collection |  |
| Model | `modelFieldSetDescription` | Needs the collection |  |
| Model | `modelNameFromId` | Needs the collection |  |
| Note | `addNote` | Needs the collection | Yes |
| Note | `addNotes` | Needs the collection |  |
| Note | `canAddNotes` | Needs the collection |  |
| Note | `canAddNotesWithErrorDetail` | Needs the collection |  |
| Note | `updateNoteFields` | Needs the collection | Yes |
| Note | `updateNote` | Needs the collection |  |
| Note | `updateNoteModel` | Needs the collection |  |
| Note | `updateNoteTags` | Needs the collection |  |
| Note | `getNoteTags` | Needs the collection |  |
| Note | `addTags` | Needs the collection | Yes |
| Note | `removeTags` | Needs the collection |  |
| Note | `getTags` | Needs the collection |  |
| Note | `clearUnusedTags` | Needs the collection |  |
| Note | `replaceTags` | Needs the collection |  |
| Note | `replaceTagsInAllNotes` | Needs the collection |  |
| Note | `findNotes` | Needs the collection | Yes |
| Note | `notesInfo` | Needs the collection | Yes |
| Note | `notesModTime` | Needs the collection | Yes |
| Note | `deleteNotes` | Needs the collection |  |
| Note | `removeEmptyNotes` | Needs the collection |  |
| Note | `canAddNote` | Needs the collection |  |
| Note | `canAddNoteWithErrorDetail` | Needs the collection |  |
| Statistic | `getNumCardsReviewedToday` | Needs the collection |  |
| Statistic | `getNumCardsReviewedByDay` | Needs the collection |  |
| Statistic | `getCollectionStatsHTML` | Needs the collection |  |
| Statistic | `cardReviews` | Needs the collection |  |
| Statistic | `getReviewsOfCards` | Needs the collection |  |
| Statistic | `getLatestReviewID` | Needs the collection |  |
| Statistic | `insertReviews` | Needs the collection |  |

4 of 122 legacy actions.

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
| Collection lifecycle | `collection.refresh` | Not yet |
| Collection lifecycle | `collection.checkIntegrity` | Not yet |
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
| Notes | `notes.planConversion` | Not yet |
| Notes | `notes.convert` | Not yet |
| Notes | `notes.findEmpty` | Not yet |
| Tags | `tags.list` | Not yet |
| Tags | `tags.add` | Not yet |
| Tags | `tags.remove` | Not yet |
| Tags | `tags.replace` | Not yet |
| Tags | `tags.deleteUnused` | Not yet |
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
| Media | `media.getDirectory` | Not yet |
| Review history | `reviews.list` | Not yet |
| Review history | `reviews.getLatestId` | Not yet |
| Statistics | `statistics.getToday` | Not yet |
| Statistics | `statistics.getReviewDays` | Not yet |
| Statistics | `statistics.getSummary` | Not yet |
| Statistics | `statistics.getHtml` | Not yet |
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
| Advanced writes | `advanced.cards.update` | Not yet |
| Advanced writes | `advanced.reviews.import` | Not yet |
| Operation tracking | `operations.get` | Not yet |
| Operation tracking | `operations.cancel` | Not yet |

0 of 96 v1 methods.
