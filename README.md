# ModDeck

An Android mod browser, installer, launcher and debugger for **Balatro**.

ModDeck lists Balatro mods from GameBanana, GitHub and Thunderstore. Tap INSTALL and it downloads
the archive and unpacks it straight into the Mods folder of your modded build. It also launches
either the modded or the vanilla game, and it can file its own bug reports to this repo.

## The app

The UI is laid out like a desktop launcher: a sidebar on the left, the deck in the middle.

| Sidebar | What it does |
| --- | --- |
| **SHOP** | The mod catalogue. Source tabs (GameBanana / GitHub / Thunderstore), search, category chips built from the loaded mods, `LOAD MORE` paging on GameBanana, install / reinstall. Rows show a thumbnail, the author, the version and a `✓ INSTALLED` badge. |
| **LIBRARY** | Everything currently in the Mods folder: name, file count, remove button. |
| **PLAY** | Big `LAUNCH` buttons for the **modded** build and for **vanilla**, each showing the detected package and version. |
| **SETUP** | Mods folder picker (auto / list / custom path), storage access, bug-report settings, diagnostics, about. |
| **LOGS** | The debugger: live log, `CHECKS` self test, `COPY`, `CLEAR`, `SEND`. |

Styling is the Balatro table: felt-green background, cream card stock rows, thick ink outlines,
mult red for actions, chip blue and gold for numbers, and a per-source stripe on every row.

## Requirements

- Android 8.0 (API 26) or newer.
- A **modded** Balatro build. ModDeck looks for these packages, modded first:
  - `systems.shorty.lmm.mmbalatro2` (Lovely Mobile Maker build, also spelled `systems.shortly...`)
  - `com.unofficial.balatro`
  - `com.playstack.balatro.android.mod`
  - `com.balatro.android`
  - vanilla: `com.playstack.balatro.android`, `com.playstack.balatro`
- "All files access", because mods live under `Android/data/<package>/files/...`.

Lovely Mobile Maker builds keep mods in `Android/data/<package>/files/save/ASET/Mods`.
Older community builds use `files/save/game/Mods` or `files/mods`. ModDeck finds the existing one
automatically; SETUP can point it anywhere else.

## Install

Grab `ModDeck.apk` from the [latest release](https://github.com/HerbertGaming39/moddeck-balatro/releases/latest).
Every release is built and attached by GitHub Actions (`.github/workflows/release.yml`).

Or build it yourself:

```sh
SDK=/path/to/android-sdk JAVA_HOME=/path/to/jdk bash build.sh
```

That writes a signed `ModDeck.apk` next to `build.sh`. Both routes use `.moddeck.keystore`, so the
CI APK and your own build install over each other.

## Logs and bug reports

Everything the app does is written to `files/logs/moddeck.log` (rolling, 192 KB cap): app launch,
page changes, every HTTP request with status, size and timing, installs, removals and errors.
An uncaught exception is copied to `files/logs/crash-*.txt` with the stack, device details and the
last log lines, and the app offers to send it the next time it starts.

A report contains the device (model, Android version, ABI, screen, memory, storage, network),
the app version, all-files access state, the resolved Mods folder, every detected game build, the
installed mod list, the log tail and the crash text. On the LOGS page, `CHECKS` re-tests GameBanana,
GitHub, Thunderstore, and whether the Mods folder is actually writable.

Reports are filed as issues on this repo:

- With a GitHub token saved in SETUP (fine-grained token with **Issues: write** on this repo),
  crashes are POSTed straight to the API — no taps. The token stays on the device.
- Without a token GitHub refuses anonymous issues, so the same report opens in the browser with the
  title and body already filled in, and you tap **Submit issue** once.

## How the sources work

- **GameBanana**: `apiv11` index filtered to the Balatro game id `21356`, 24 per page; install pulls
  the newest file of that mod.
- **GitHub**: unauthenticated repo search for `balatro`, prefers a `.zip` release asset, then the
  release zipball, then the default-branch archive.
- **Thunderstore**: the whole `/c/balatro/api/v1/package/` catalogue in one request, newest version
  per package, deprecated packages skipped; install uses `package/download/<owner>/<name>/<version>/`.
- **Installer**: strips one wrapper folder (`Mod.zip` → `Mods/Mod/`), skips `__MACOSX`,
  `.DS_Store` and `..` entries.

## Build

No Gradle and no AndroidX — plain Java against the platform SDK, built with
`aapt2 → javac → d8 → zipalign → apksigner`. Needs build-tools 34.0.0 and
`platforms/android-34`. The keystore in the repo root is a throwaway debug key (password
`android`), committed so CI and local builds share one signing identity.

## Status

Version 1.3. The APK builds and is signed, and the archive-to-Mods-folder extraction plus the
Thunderstore catalogue were checked against real data. The app has not been run on a phone or
emulator yet, so the new sidebar layout and on-device folder access are untested by eye.
