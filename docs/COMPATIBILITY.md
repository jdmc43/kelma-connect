# Compatibility

KelmaConnect 1.0 answers every action of Anki-Connect's legacy API and every method of its API v1 that applies
to Kelma Review (105 of 122 legacy actions and 85 of 96 v1 methods), as Anki-Connect's guides describe them
([legacy](https://github.com/FooSoft/anki-connect/blob/master/API_LEGACY.md),
[v1](https://github.com/FooSoft/anki-connect/blob/master/API_V1.md)).

**Dropped** actions and methods are those that only make sense inside Anki. A legacy action answers as Anki-Connect
does for a name it doesn't know (`unsupported action`), and `apiReflect` doesn't list it. An API v1 method answers
`unsupportedCapability` (1006) with the reason, and `api.describe` lists it only among the unsupported. Where an
action that stays carries Anki-only fields, such as ease in card information or Anki's deck-option settings, the
reply leaves those fields out.

The collection actions use Kelma Review's plugin collection API and Browse's Anki search syntax, both in Kelma Review
1.0.33; some need 1.0.34 (below).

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
  fields. `modelTemplateAdd` adds a card template last and makes its cards; `modelTemplateRemove` deletes the
  template's cards (both need Kelma Review 1.0.34). A template keeps the number its cards carry when another is
  removed, so Kelma keeps templates in the order they were added.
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

Where API v1 differs from Anki-Connect's (on top of the above):
- **Ids** are the legacy API's numbers as decimal strings; a deck preset's is its options group's number.
- **Sessions:** one per Kelma account. Switching accounts restarts KelmaConnect, so a session (with its cursors and
  state tokens) ends there; the `profiles.switch` operation is finished by the KelmaConnect that starts.
- **Scheduling:** Kelma schedules with FSRS only. A card's `sm2EasePermille` is 0 and `fsrsMemory` is its FSRS
  memory; a new card's due is `{"kind":"position","position":0}` (Kelma doesn't number new cards). Learning steps
  aren't counted (`remainingSteps` 0, `learningIntervalSeconds` null). State tokens stop matching when the card
  changes, the account switches or the day turns. `scheduling.answer` caps the time taken at the deck's answer
  limit. `scheduling.getQueue` reads the deck the reviewer shows, or the last one opened with
  `application.navigate`. `scheduling.reset` always starts the card as new and keeps its counts. Kelma's day starts
  at the learner's day-start hour (with Kelma Review 1.0.33, which doesn't tell plugins it, local midnight).
- **Decks** are all normal. `decks.getCounts` without subdecks takes their counts from the deck's.
- **Deck presets** are the legacy groups: a deck's own options show as a preset named as the deck, which can be read
  and changed and given back to its deck, but not shared, renamed or deleted. Settings are those `getDeckConfig`
  gives, by v1's names; a patch may name Anki's others (each is checked), which Kelma leaves alone.
  `rescheduleFsrs` is accepted; Kelma doesn't reschedule cards when options change.
- **Note types:** Anki's display settings (field fonts, descriptions, Browse appearance) are accepted and not kept;
  `sortField` must be the first field, LaTeX settings empty, and a template's `deck` null. `noteTypes.editStructure`
  adds card templates last and removes them with their cards, and doesn't move them.
- **Media:** a name holding a different file gets a new name; `collision: "replace"` works only before the file
  has synced.
- **Browser, editors and reviewer:** Browse selects several cards with ⌘/Ctrl- and Shift-click, and sorts by its
  own columns (`question`, `answer`, `deck`, `stage`, `due`, `added`, `tags`; v1's `noteFld`, `cardDue`, `noteCrt`
  and `noteTags` mean the same). Editors are Kelma's (`variant: "custom"`): Browse's note editor, and the Add
  screen as the one Add editor (`"add"`). The reviewer's state token also covers the side shown.
  `application.importFile` returns `completed: false`: Kelma's Import asks the learner what to import.
- **Undo** (`collection.undo`) takes back the newest of KelmaConnect's own changes (notes, tags, moves, flags,
  suspending, burying, deck renames and options, note type edits that don't move fields) and the answers given since
  it started, in the reviewer or through the API. Deletions, imports, presets, resets and due dates can't be undone,
  and end what Undo reaches.
- **With Kelma Review 1.0.33** (before these were in its plugin API): renaming decks, deleting note types and adding or
  removing card templates answer `unsupportedCapability`; Browse tells only the card it shows and can't be sorted; the
  Add editor can't be read or updated; and Undo is the reviewer's, for the last answer.
- **Notifications** (requests without an `id`) run nothing: only reads may, and their replies would be dropped.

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
| `apiLogPath`: each request and its reply appended to the file | Yes |
| API v1 at `/api/v1`: JSON-RPC 2.0, named parameters, batches of 100, notifications (204) | Yes |
| API v1 `apiKey` as `Authorization: Bearer`; `access.requestPermission` exempt | Yes |
| API v1 rejections with empty bodies: 405 (not POST), 413 (over 16 MiB), 403 (origin), 401 (key) | Yes |
| API v1 operations (`operations.get`, `operations.cancel`), cursors, sessions, `api.execute` | Yes |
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
| Model | `modelTemplateReposition` | Dropped: Kelma keeps card templates in the order they were added |  |
| Model | `modelTemplateAdd` | Yes, with Kelma Review 1.0.34 | Last; makes its cards |
| Model | `modelTemplateRemove` | Yes, with Kelma Review 1.0.34 | Deletes its cards |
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
| Statistic | `insertReviews` | Dropped: Kelma works a card's schedule out from its history, so inserted reviews would reschedule it |  |

105 of 105 legacy actions; 17 dropped.

## API v1 methods

| Group | Method | Status |
|---|---|---|
| Discovery and ordered execution | `api.describe` | Yes |
| Discovery and ordered execution | `api.execute` | Yes |
| Access permissions | `access.requestPermission` | Yes |
| Profiles | `profiles.list` | Yes |
| Profiles | `profiles.getActive` | Yes |
| Profiles | `profiles.switch` | Yes |
| Collection lifecycle | `collection.get` | Yes |
| Collection lifecycle | `collection.sync` | Yes |
| Collection lifecycle | `collection.refresh` | Dropped: rereads Anki's collection after another program changed it; Kelma's is never stale that way |
| Collection lifecycle | `collection.checkIntegrity` | Dropped: Kelma has no Check Database |
| Collection lifecycle | `collection.undo` | Yes |
| Notes | `notes.get` | Yes |
| Notes | `notes.getMany` | Yes |
| Notes | `notes.search` | Yes |
| Notes | `notes.validate` | Yes |
| Notes | `notes.validateMany` | Yes |
| Notes | `notes.create` | Yes |
| Notes | `notes.createMany` | Yes |
| Notes | `notes.update` | Yes |
| Notes | `notes.delete` | Yes |
| Notes | `notes.planConversion` | Dropped: Kelma can't move a note to another note type (dropped for 1.0) |
| Notes | `notes.convert` | Dropped: Kelma can't move a note to another note type (dropped for 1.0) |
| Notes | `notes.findEmpty` | Dropped: Kelma has no empty-cards tool |
| Tags | `tags.list` | Yes |
| Tags | `tags.add` | Yes |
| Tags | `tags.remove` | Yes |
| Tags | `tags.replace` | Yes |
| Tags | `tags.deleteUnused` | Dropped: Kelma's tags exist only on notes, so none can be unused |
| Cards | `cards.get` | Yes |
| Cards | `cards.getMany` | Yes |
| Cards | `cards.search` | Yes |
| Cards | `cards.render` | Yes |
| Cards | `cards.move` | Yes |
| Cards | `cards.setSuspended` | Yes |
| Cards | `cards.setFlags` | Yes |
| Scheduling | `scheduling.get` | Yes |
| Scheduling | `scheduling.getQueue` | Yes |
| Scheduling | `scheduling.predict` | Yes |
| Scheduling | `scheduling.getDue` | Yes |
| Scheduling | `scheduling.answer` | Yes |
| Scheduling | `scheduling.answerMany` | Yes |
| Scheduling | `scheduling.repositionNewCards` | Dropped: Kelma has no new-card positions; new cards come in the order their deck's options set |
| Scheduling | `scheduling.reset` | Yes |
| Scheduling | `scheduling.setDueDate` | Yes |
| Decks | `decks.list` | Yes |
| Decks | `decks.get` | Yes |
| Decks | `decks.create` | Yes |
| Decks | `decks.update` | Yes |
| Decks | `decks.delete` | Yes |
| Decks | `decks.getCounts` | Yes |
| Deck presets | `deckPresets.list` | Yes |
| Deck presets | `deckPresets.get` | Yes |
| Deck presets | `deckPresets.create` | Yes |
| Deck presets | `deckPresets.update` | Yes |
| Deck presets | `deckPresets.assign` | Yes |
| Deck presets | `deckPresets.delete` | Yes |
| Note types | `noteTypes.list` | Yes |
| Note types | `noteTypes.get` | Yes |
| Note types | `noteTypes.create` | Yes |
| Note types | `noteTypes.update` | Yes |
| Note types | `noteTypes.editStructure` | Yes; card templates are added last and not moved |
| Note types | `noteTypes.getTemplateUsage` | Yes |
| Note types | `noteTypes.replaceText` | Yes |
| Note types | `noteTypes.deleteUnused` | Yes |
| Media | `media.store` | Yes |
| Media | `media.get` | Yes |
| Media | `media.list` | Yes |
| Media | `media.delete` | Yes |
| Media | `media.getDirectory` | Dropped: Kelma keeps media in its own storage, not a folder to drop files into |
| Review history | `reviews.list` | Yes |
| Review history | `reviews.getLatestId` | Yes |
| Statistics | `statistics.getToday` | Yes |
| Statistics | `statistics.getReviewDays` | Yes |
| Statistics | `statistics.getSummary` | Yes |
| Statistics | `statistics.getHtml` | Dropped: Anki's HTML statistics report; Kelma's statistics are its own |
| Package import and export | `packages.import` | Yes |
| Package import and export | `packages.export` | Yes |
| Browser | `browser.open` | Yes |
| Browser | `browser.getSelection` | Yes |
| Browser | `browser.select` | Yes |
| Editors | `editors.openNote` | Yes |
| Editors | `editors.openAdd` | Yes |
| Editors | `editors.updateDraft` | Yes |
| Reviewer | `reviewer.get` | Yes |
| Reviewer | `reviewer.startTimer` | Yes |
| Reviewer | `reviewer.showQuestion` | Yes |
| Reviewer | `reviewer.showAnswer` | Yes |
| Reviewer | `reviewer.answer` | Yes |
| Reviewer | `reviewer.playAudio` | Yes |
| Application | `application.navigate` | Yes |
| Application | `application.importFile` | Yes |
| Application | `application.exit` | Yes |
| Advanced writes | `advanced.cards.update` | Dropped: writes Anki's raw card columns, which Kelma doesn't have |
| Advanced writes | `advanced.reviews.import` | Dropped: Kelma works a card's schedule out from its history, so imported reviews would reschedule it |
| Operation tracking | `operations.get` | Yes |
| Operation tracking | `operations.cancel` | Yes |

85 of 85 v1 methods; 11 dropped.
