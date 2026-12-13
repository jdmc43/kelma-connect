# KelmaConnect

Anki-Connect's API for [Kelma Review](https://github.com/jdmc43/kelma-review), so the tools made for Anki-Connect,
such as [asbplayer](https://github.com/killergerbah/asbplayer) and Yomitan, work with Kelma Review on your
computer. It is a Kelma Review desktop plugin, and listens where Anki-Connect does: `http://127.0.0.1:8765`.

## Status

**0.6** answers 103 of the 107 legacy actions 1.0 will have, with Anki-Connect's parameters, results and error words:
- everything asbplayer uses;
- notes: adding one or many (with the duplicate check and audio, video and pictures), checking whether they can
  be added, updating fields and tags, tags across the collection, deleting;
- cards: information (rendered, with the next intervals), suspending, due checks, intervals, answering,
  relearning, forgetting, due dates;
- decks: names and ids, today's counts, moving cards, deleting, and their options groups (Kelma's presets);
- note types: names, ids, templates, styling, fields on templates; changing templates, styling and fields;
- review history, cards reviewed each day, and reading and deleting media;
- profiles (Kelma's accounts on this device), syncing, and exporting and importing `.apkg` packages;
- Kelma's screens: Browse and its selection, the Add screen, the deck list and overview, the reviewer's controls
  (show the answer, answer, undo, replay audio), importing a file, and quitting;
- the protocol, with `version`, `requestPermission` (Kelma asks you in a dialog), `apiReflect` and `multi`.

**0.7** adds Anki-Connect's API v1 at `http://127.0.0.1:8765/api/v1`: JSON-RPC 2.0 with named parameters, 85 of
the 87 methods 1.0 will have (all but repositioning new cards and importing review history), with sessions,
cursors, operations, `api.execute` and `api.describe`.

It needs **Kelma Review 1.0.33 or later** for Mac, Windows or Linux; with 1.0.34, API v1 also renames decks,
deletes note types, works with several cards selected in Browse, sorts Browse, reads the Add screen and undoes its
own changes. Where it differs from Anki-Connect is in
[docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).

**1.0** will answer every action of Anki-Connect's legacy API and every method of its API v1 that applies to Kelma
Review (107 actions and 87 methods), as Anki-Connect's guides describe them. Those that only make sense inside Anki
are dropped: ease factors (Kelma schedules with FSRS only), Anki's raw card columns, Check Database, the media folder,
field fonts, unused tags, empty cards, the HTML statistics report, reloading the collection, and changing a note's
type. [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) tracks each one, starting with the actions asbplayer uses.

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
