# Mod Deck 2.1

A Balatro-styled mod browser, installer and launcher for Android.

Built as a plain-Java Android app (no Gradle, no AndroidX): `aapt2 → javac → d8 → zipalign → apksigner`.

## What's new in 2.0

- **VERSION SWITCHING for every mod** — not just the newest file. Long-press any shop card (or tap
  VERSIONS in its details) and every published build is listed, newest first, with date and size:
  GitHub releases, every Thunderstore upload, every GameBanana file. Tap one to install it in
  place. LIBRARY → VERSIONS does the same for a mod that is already installed, months later.
- **Installed versions are remembered** — the library shows `v1.4.2` next to the folder, and
  **ROLLBACK** puts the build you replaced back with one tap.
- **CHECK UPDATES** scans every tracked mod for a newer published version and marks the rows.
- **CRASH explainer** — a new page that reads a crash file, or a log you paste, and says in plain
  words what failed, why, and which screen fixes it (grant lost, Lovely/Lua error, out of memory,
  network, broken APK, save lock, mod version drift). One tap to turn mods off and test.
- **Balatro's own logs, in the app** — LOGS now switches between Mod Deck's log and the game's
  log files (Lovely, SMODS, the game log) read straight from `Android/data/<game>/files`, or from
  the folder you granted on Android 11+. Tap a log to read it, copy it, or explain it.
- **MODS OFF / ON** — parks every mod in app storage and puts it back; the fastest way to prove a
  mod caused a crash.
- **BACKUP & RESTORE** — zips the whole Mods folder into app storage and writes each folder back
  later (one zip, many mods, no PC needed).
- **Notes, hidden mods, recent filter, shuffle, sort, per-mod diagnosis**, speed and time left on
  downloads, 1–3 simultaneous installs, two new colour decks.
- **RANDOM (2.1)** — a page that deals random mods: choose 1–12 cards, the source, and a
  popularity **MIN/MAX** (views, stars or downloads), plus skip installed / skip starred.

Everything above is a switch in **FEATURES**, so any part can be turned off without losing data.

## Screens

- **SHOP** — the whole GameBanana Balatro catalogue (all ~155 submissions, loaded up front), GitHub
  search and the Thunderstore package list, with category chips and instant search across name,
  author, category, description and repository name. Tapping INSTALL keeps you in the shop: the
  card's pill turns into live progress (`QUEUED`, `42%`, `UNZIP 80%`) and the header counts what is
  running. The ★ saves a mod; **★ FAVES**, **✓ INSTALLED**, **↻ RECENT** and **✖ HIDDEN** filter any
  source. **♠ SHUFFLE** opens a random mod. **SORT** cycles source order, A-Z, installed first and
  by author.
- **DOWNLOADS** — the queue. One to three installs run at once (SETUP → INSTALLS), each row shows
  live bytes, percent, speed and time left, and any task can be cancelled, retried or reported.
  **FROM FILE** installs a zip already on the phone.
- **RANDOM** — deals 1–12 mods from the catalogue with popularity min/max limits, a source
  choice, skip-installed / skip-starred, then INSTALL, VERSIONS or INFO on any card.
- **LIBRARY** — what is in `Mods/` now: file count, recorded version, note, and buttons for
  VERSIONS, ROLLBACK, UPDATE, NOTE, REMOVE, plus MODS OFF/ON, DIAGNOSE, CHECK UPDATES and BACKUP.
- **PACKS** — modpacks. Keep several sets ("QoL only", "Vanilla+", "Hard mode") and switch the
  `Mods/` folder between them; the active set is listed first with its mod count.
- **PLAY** — launch the modded build or the untouched one.
- **SETUP** — mods folder (system folder grant / direct path / custom / auto), colour decks, the
  rotating table, simultaneous installs, feature summary, reporting, updates, diagnostics, data
  resets.
- **LOGS** — Mod Deck's log and the game's logs, storage checks, crash capture and one-tap issue
  reporting to GitHub.
- **CRASH** — the newest crash explained, a paste-a-log box, report, delete, and a link to the
  screen each cause needs.
- **FEATURES** — 23 switches, grouped SHOP / LIBRARY / DOWNLOADS / LOGS / LOOK / APP.

## Features and their switches

| Feature | Default | What it does |
| --- | --- | --- |
| Version switching | on | Version list per mod, install any build |
| Sort button | on | Source order / A-Z / installed first / author |
| Compact cards | off | Tighter rows without the stats line |
| Cover art | on | Load thumbnails (off saves data and memory) |
| Shuffle | on | Open a random mod |
| Random draw | on | A page that deals random mods with min/max popularity |
| Hide mods | on | Hide from the shop, HIDDEN chip to manage |
| Recent chip | on | Show what was installed in the last 14 days |
| Share a mod | on | Share the page link or details |
| Installed versions | on | Remember and show what was unpacked |
| Rollback | on | One tap back to the replaced build |
| Check updates | on | Scan tracked mods for newer versions |
| Mods off / on | on | Park everything for troubleshooting |
| Mod notes | on | A short note per mod |
| Diagnose | on | Folder, build, write test, network, storage |
| Backup & restore | on | Zip Mods and write it back |
| Speed and time left | on | Transfer speed and ETA in the queue |
| Simultaneous installs | on | 1–3 at once, chosen in SETUP |
| Crash explainer | on | Plain-English crash analysis |
| Game logs | on | Read Balatro's logs inside LOGS |
| Colour decks | on | Palettes and the rotating table |
| Update check | on | Look for a newer Mod Deck at launch |
| What's new | on | Changelog once per version |

## Mod version switching

Every source is asked for its full version history on demand:

- **GitHub** — `/repos/<repo>/releases`, every release with a `.zip` asset (or the source archive
  when a release has none).
- **Thunderstore** — the package's `versions` array: every upload, its size and date.
- **GameBanana** — the submission's `_aFiles`, newest first, with file size and date.

The chosen build is downloaded and unpacked exactly like a normal install, replacing
`Mods/<folder>`; other mods are untouched. The install queue records what landed and the URL it
came from, so ROLLBACK and CHECK UPDATES work without re-reading the catalogue.

## Game logs and the crash explainer

`Android/data/<game>/files` is scanned for `*.log` and log-like `*.txt` files; on Android 11+ the
folder granted in SETUP is scanned through SAF as well. The LOGS → GAME LOGS tab lists them with
size and date, opens any of them, and can hand one to the crash explainer.

The explainer matches real signatures — storage grants, Lovely/SMODS/Lua tracebacks, out of
memory, DNS/timeouts, missing classes, native library mismatches, locked saves, ANRs — and prints
the cause, what it means, and the fix, with a button to the screen that does it. Logs from other
people can be pasted with **CRASH → PASTE A LOG**.

## Modpacks and safe mode

Balatro loads every folder inside `Mods/`, so a pack switch moves the folders that are there into
the pack you are leaving and moves the chosen pack's folders back in. Nothing is downloaded twice
and no mod is deleted:

- **NEW PACK** creates a set and switches to it; tick *copy the installed mods* to duplicate.
- **SWITCH** stores the current mods and loads the other pack.
- **RENAME** / **DELETE** manage the list; the active pack cannot be deleted.
- **CANCEL** stops a switch mid-way (packs are already consistent).

**MODS OFF** uses the same machinery to park every entry in a hidden `.parked` folder and puts it
back on MODS ON. Pack switching is blocked while mods are parked, so nothing can be filed under
the wrong pack.

## Folder access (Android 11 and newer)

Android 11+ does not let one app write into another app's `Android/data` folder — all-files access
does not cover it, and the document picker cannot grant it from the storage root.

The one rootless route is a folder the user grants with `ACTION_OPEN_DOCUMENT_TREE`, opened inside
the game folder:

1. Create the modded build with Lovely Mobile Maker, install it and run it once.
2. In Mod Deck open **SETUP → CHOOSE FOLDER**.
3. Open `Android/data/<game package>/files/save` and tap **Use this folder**.

Mod Deck then writes mods through that grant (`system folder grant` mode) and keeps it across
launches. Direct paths still work on Android 10 and older, or for a folder the app owns.

Mods land in `files/save/ASET/Mods/<Mod Name>/` — restart Balatro after installing or switching.

## Themes and the table

Seven colour decks (Felt Table, Crimson Deck, Midnight Arcade, Gold Rush, Noir Deck, Bubblegum,
Ice Table) in **SETUP → TABLE**, plus the Balatro-style pinwheel background that slowly turns
behind every screen. The swirl is baked into one bitmap and rotated as a single texture, so it
stays cheap; it can be switched off in the same card or the whole card hidden in FEATURES.

## In-app updates

**SETUP → CHECK FOR UPDATES** (and a silent check at launch, if the feature is on) reads the latest
GitHub release, compares it with the installed version, and downloads `ModDeck.apk` right into the
app with a progress bar. Tapping INSTALL hands the APK to the system installer through a small
bundled `ApkProvider`, so nothing has to be downloaded by hand.

## Build

```bash
JAVA_HOME=/path/to/jdk SDK=/path/to/android-sdk bash build.sh
```

Needs build-tools 34.0.0 and `platforms/android-34`. The script signs with `.moddeck.keystore`
(alias `moddeck`, password `android`) so every release installs over the previous one.

CI does the same on every `v*` tag through `.github/workflows/release.yml` and attaches
`ModDeck.apk` to the release.

## Reporting

**LOGS → SEND** builds a report with the device, app version, mods folder, installed mods and the
recent log. With a fine-grained GitHub token saved in SETUP (Issues: write) it is filed
automatically; without one it opens the GitHub composer pre-filled. CRASH → REPORT sends the crash
itself.
