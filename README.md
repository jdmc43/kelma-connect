# KelmaConnect

Anki-Connect's API for [Kelma Review](https://github.com/jdmc43/kelma-review), so the tools made for Anki-Connect,
such as [asbplayer](https://github.com/killergerbah/asbplayer) and Yomitan, work with Kelma Review on your
computer. It is a Kelma Review desktop plugin, and listens where Anki-Connect does: `http://127.0.0.1:8765`.

## Status

**1.0** answers every action of Anki-Connect's legacy API and every method of its API v1 that applies to Kelma
Review (105 actions and 85 methods), with Anki-Connect's parameters, results and errors:
- everything asbplayer uses;
- notes: adding one or many (with the duplicate check and audio, video and pictures), checking whether they can
  be added, updating fields and tags, tags across the collection, deleting;
- cards: information (rendered, with the next intervals), suspending, flags, due checks, intervals, answering,
  relearning, forgetting, due dates;
- decks: names and ids, today's counts, moving cards, renaming, deleting, and their options groups (Kelma's
  presets);
- note types: names, ids, templates, styling and fields; adding and removing card templates, and deleting unused
  note types;
- review history, cards reviewed each day, statistics, and media;
- profiles (Kelma's accounts on this device), syncing, and exporting and importing `.apkg` packages;
- Kelma's screens: Browse and its selected cards, the Add screen, the deck list and overview, the reviewer's
  controls, importing a file, and quitting;
- the legacy protocol at `/` (`version`, `requestPermission`, `apiReflect`, `multi`), and API v1 at `/api/v1`:
  JSON-RPC 2.0 with named parameters, sessions, cursors, operations, Undo, `api.execute` and `api.describe`.

**Kelma's words** (1.1, with Kelma Review 1.0.35 or later): three actions of Kelma's own, so the Kelma Language
Learning Extension shows and changes the same words as Kelma Review's Words view (and KelmaSync): `kelmaWordLanguages`;
`kelmaWords` `{language}`, the learner's marks, links, corrections, own words, meanings and the linked notes' cards in
KelmaSync's shape, notes numbered as every other action numbers them; and `kelmaWordOperations` `{operations}`,
KelmaSync's word operations (mark, link, corrections, own words, meanings), recorded at once and synced with Kelma
Review's next sync.

Those that only make sense inside Anki are dropped: ease factors (Kelma schedules with FSRS only), Anki's raw card
columns, Check Database, the media folder, field fonts, unused tags, empty cards, the HTML statistics report,
reloading the collection, changing a note's type, reordering card templates, new-card positions, and inserting
review history (Kelma works a card's schedule out from its history). [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)
lists each one and where KelmaConnect differs from Anki-Connect.

It needs **Kelma Review 1.0.33 or later** for Mac, Windows or Linux. Kelma Review 1.0.34's plugin API adds renaming
decks, deleting note types, adding and removing card templates, several cards selected in Browse and its sorting,
reading the Add screen, the learner's study day, and Undo of KelmaConnect's own changes.

## Install

1. Download `kelma-connect-<version>.jar` from this repository's
   [releases](https://github.com/jdmc43/kelma-connect/releases).
2. In Kelma Review for Mac, Windows or Linux, open **Options**, then **Plugins**, and choose **Install plugin (.jar)**.

Anki-Connect uses the same port. If Anki is open with Anki-Connect, close it, or give KelmaConnect another port
(below).

**Browser extensions** such as asbplayer and Yomitan need your permission once: the first time one connects, Kelma
Review asks whether to let it use KelmaConnect (Allow, Not now, Never). Until you choose Allow, the app shows
"Kelma Review is asking whether … may use KelmaConnect"; after Allow, try again in the app. **KelmaConnect: status** (Cmd/Ctrl+K) shows the address and the allowed apps.

## Settings

The settings are in `~/.kelma-connect/config.json` and use Anki-Connect's names and defaults. Turn the plugin off and
on after changing them.

| Setting | Default | |
|---|---|---|
| `webBindAddress` | `127.0.0.1` | The address it listens on |
| `webBindPort` | `8765` | The port |
| `apiKey` | `null` | When set, every request but `requestPermission` must send it: as `key` (legacy), or as `Authorization: Bearer` (API v1) |
| `webCorsOriginList` | `["http://localhost"]` | Browser origins allowed; `"*"` allows all |
| `ignoreOriginList` | `[]` | Origins never asked about |
| `apiLogPath` | `null` | A file each request and its reply are appended to |

## Build

```bash
./gradlew test jar    # → build/libs/kelma-connect-<version>.jar
```

It needs a JDK 17 or later and has no dependencies. Kelma Review's plugin API (`tech.kelma.plugin`) is provided by
the app at run time; `src/api` is a compile-only copy of it. The version is the one in
`src/main/resources/kelma-plugin.json`.

## Clean room

KelmaConnect is written from Anki-Connect's published API documentation and its observable behavior. It contains
no Anki-Connect or Anki code. It is not affiliated with Anki, Ankitects or Anki-Connect; "Anki" is a trademark of
Ankitects Pty Ltd.

## License

[Apache License 2.0](LICENSE), like Kelma Review.
