# KelmaConnect

Anki-Connect's API for [Kelma Review](https://github.com/jdmc43/kelma-review), so the tools made for Anki-Connect,
such as [asbplayer](https://github.com/killergerbah/asbplayer) and Yomitan, work with Kelma Review on your
computer. It is a Kelma Review desktop plugin, and listens where Anki-Connect does: `http://127.0.0.1:8765`.

## Status

**0.1** speaks Anki-Connect's protocol:
- It accepts legacy requests at versions 4 to 6, with the optional API key.
- It handles browser origins and their permission.
- It answers `version`, `requestPermission`, `apiReflect` and `multi`.

The actions that read or change your cards (decks, notes, cards, note types, media) need Kelma Review to give plugins
access to the collection, which is the next step. Until then they answer `unsupported action`.

**1.0** will answer every action of Anki-Connect's legacy API and every method of its API v1 that applies to Kelma
Review (107 actions and 87 methods), as Anki-Connect's guides describe them. Those that only make sense inside Anki
are dropped: ease factors (Kelma schedules with FSRS only), Anki's raw card columns, Check Database, the media folder,
field fonts, unused tags, empty cards, the HTML statistics report, reloading the collection, and changing a note's
type. [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) tracks each one, starting with the actions asbplayer uses.

## Install

1. Download `kelma-connect-<version>.jar` from the [plugins page](https://kelmareview.net/plugins) or this
   repository's releases.
2. In Kelma Review for Mac, Windows or Linux, open **Options**, then **Plugins**, and choose **Install plugin (.jar)**.

Anki-Connect uses the same port. If Anki is open with Anki-Connect, close it, or give KelmaConnect another port
(below).

**Browser extensions** such as asbplayer ask for permission first. Kelma Review's plugins can't show a dialog yet, so
the request waits, and Plugin Manager's log says which app asked. To allow it, run **KelmaConnect: allow the app that
asked** from Cmd/Ctrl+K. **KelmaConnect: status** shows the address, the allowed apps and those waiting.

## Settings

The settings are in `~/.kelma-connect/config.json` and use Anki-Connect's names and defaults. Turn the plugin off and
on after changing them.

| Setting | Default | |
|---|---|---|
| `webBindAddress` | `127.0.0.1` | The address it listens on |
| `webBindPort` | `8765` | The port |
| `apiKey` | `null` | When set, every request but `requestPermission` must send it as `key` |
| `webCorsOriginList` | `["http://localhost"]` | Browser origins allowed; `"*"` allows all |
| `ignoreOriginList` | `[]` | Origins never asked about |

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
