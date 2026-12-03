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
| **SETUP** | Mods folder (system folder grant, direct path, custom path, auto), storage access, bug-report settings, diagnostics, about. |
| **LOGS** | The debugger: live log, `CHECKS` self test, `COPY`, `CLEAR`, `SEND`. |

Styling is the Balatro table: felt-green background, cream card stock rows, thick ink outlines,
muted red for actions, chip blue and gold for numbers, and a per-source stripe on every row.

## Requirements

- Android 8.0 (API 26) or newer.
- A **modded** Balatro build. ModDeck looks for these packages, modded first:
  - `systems.shorty.lmm.mmbalatro2` (Lovely Mobile Maker build, also spelled `systems.shortly...`)
  - `com.unofficial.balatro`
  - `com.playstack.balatro.android.mod`
  - `com.balatro.android`
  - vanilla: `com.playstack.balatro.android`, `com.playstack.balatro`

Lovely Mobile Maker builds keep mods in `Android/data/<package>/files/save/ASET/Mods`.
Older community builds use `files/save/game/Mods` or `files/mods`. ModDeck finds the existing one
automatically; SETUP can point it anywhere else.

## Folder access (Android 11 and newer)

Android 11 changed what apps may touch. This is why 1.3.x installs failed with
`Could not create …/Android/data/<package>/files/save/ASET/Mods` even with all-files access granted:

- **All-files access** (`MANAGE_EXTERNAL_STORAGE`) writes to shared storage, but explicitly **not**
  into other apps' `Android/data` folders.
- **`ACTION_OPEN_DOCUMENT_TREE`** cannot grant `Android/data` from the storage root either.

The one rootless route is a folder grant the system picker hands out when it is already aimed inside
that folder. ModDeck 1.4.0 does exactly that:

1. Run the game once (it creates `ASET/Mods`), or let ModDeck create it after step 2.
2. SETUP → **CHOOSE FOLDER**. The picker opens at
   `Android/data/<game>/files/save`.
3. Tap **Use this folder** → **Allow**.

ModDeck keeps that permission across restarts and writes, lists and deletes mods through it. The
picker accepts `files/save` (the parent of `ASET`), `ASET` itself, or `Mods` itself. `PICK FOLDER`
on the LIBRARY page opens the same picker.

`DIRECT PATH`, `CUSTOM` and `AUTO` still exist for Android 10 and older, or for a folder the app can
really write (e.g. a storage the user owns). When an install does fail, the dialog now says whether
the folder is the problem, appends the fix, and offers `Folder setup`.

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
page changes, every HTTP request with status, size and timing, installs, removals, the resolved
mods target and its mode, and errors.
An uncaught exception is copied to `files/logs/crash-*.txt` with the stack, device details and the
last log lines, and the app offers to send it the next time it starts.

A report contains the device (model, Android version, ABI, screen, memory, storage, network),
the app version, all-files access state, whether the target is writable, the resolved mods target
(path or granted folder), every detected game build, the installed mod list, the log tail and the
crash text. On the LOGS page, `CHECKS` re-tests GameBanana, GitHub, Thunderstore, and writes and
deletes a probe file through the real target.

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
  `.DS_Store` and `..` entries, then writes through the resolved target (plain path or SAF folder).

## Build

No Gradle and no AndroidX — plain Java against the platform SDK, built with
`aapt2 → javac → d8 → zipalign → apksigner`. Needs build-tools 34.0.0 and `platforms/android-34`.
The keystore in the repo root is a throwaway debug key (password `android`), committed so CI and
local builds share one signing identity.

## Status

Version 1.4.0 (`versionCode 6`). The APK builds and is signed, and the archive-to-Mods-folder
extraction plus the Thunderstore catalogue were checked against real data. The 1.4.0 storage rework
(the SAF folder grant, the picker, probe and diagnostics) compiles and is wired through every page,
but it has not been run on a phone: the folder grant and the picker's behaviour on a vendor build
still need a device test.
