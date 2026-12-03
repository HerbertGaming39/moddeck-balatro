# Mod Deck

A Balatro-styled mod browser, installer and launcher for Android.

Built as a plain-Java Android app (no Gradle, no AndroidX): `aapt2 → javac → d8 → zipalign → apksigner`.

## What it does

- **SHOP** — the whole GameBanana Balatro catalogue (all ~155 submissions, loaded up front), GitHub
  search and the Thunderstore package list, with category chips and instant search across name,
  author, category, description and repository name. Tapping INSTALL keeps you in the shop: the
  card's pill turns into live progress (`QUEUED`, `42%`, `UNZIP 80%`) and the header counts what is
  running. The ★ beside each card saves a mod, and the **★ FAVES** / **✓ INSTALLED** chips filter any
  source down to your picks or to what is already in `Mods/`; stars are remembered between launches.
- **DOWNLOADS** — the queue behind those installs, if you want to watch it. Two download at once,
  the rest wait, each row shows live bytes, percent and per-file install progress, and any task can
  be cancelled, retried or reported. **FROM FILE** installs a zip that is already on the phone (the
  system file picker copies it into the app's cache, then it unpacks like any shop install), so a
  mod downloaded in a browser does not need to be moved by hand. The app never blocks while a mod is
  being written.

Installs stream the archive from a temp file straight into `Mods/`, entry by entry, so a big mod is
never held in memory twice and cannot run the app out of memory.
- **LIBRARY** — what is actually inside `Mods/` right now, with per-mod file counts and removal.
- **PACKS** — modpacks. Keep several sets of mods ("QoL only", "Vanilla+", "Hard mode") and
  switch the `Mods/` folder between them; the active set is listed first with its mod count.
- **PLAY** — launch the modded build or the untouched one.
- **SETUP** — mods folder (system folder grant / direct path / custom / auto), theme, rotating
  background, bug reporting, update check, diagnostics.
- **LOGS** — the in-app log plus storage checks, crash capture and one-tap issue reporting to GitHub.

## Modpacks

Balatro loads every folder inside `Mods/`, so a pack switch moves the folders that are there into
**PACKS → NEW PACK** and moves the chosen pack's folders back in. Nothing is downloaded twice and
no mod is deleted:

- **NEW PACK** creates a set and switches to it. Leave *Start it with a copy of the mods installed
  now* unticked for a fresh set; tick it to duplicate what you have.
- **SWITCH** stores the current mods in the pack you are leaving and loads the other one.
- **RENAME** / **DELETE** manage the list; the active pack cannot be deleted.
- **CANCEL** stops a switch mid-way (the packs are already consistent, so nothing is lost).

Pack folders live in Mod Deck's own storage, which is always writable, so switching works the same
whether the Mods folder is a plain path or a system folder grant. Restart Balatro after a switch.

## Themes and the table

Five colour decks (Felt Table, Crimson Deck, Midnight Arcade, Gold Rush, Ice Table) in
**SETUP → TABLE**, plus the Balatro-style pinwheel background that slowly turns behind every screen.
The swirl is baked into one bitmap and rotated as a single texture, so it stays cheap; it can be
switched off in the same card.

## In-app updates

**SETUP → CHECK FOR UPDATES** (and a silent check at launch) reads the latest GitHub release,
compares it with the installed version, and downloads `ModDeck.apk` right into the app with a
progress bar. Tapping INSTALL hands the APK to the system installer through a small bundled
`ApkProvider`, so nothing has to be downloaded by hand.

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

Mods land in `files/save/ASET/Mods/<Mod Name>/` — restart Balatro after installing.

## Build

```bash
JAVA_HOME=/path/to/jdk SDK=/path/to/android-sdk bash build.sh
```

Needs build-tools 34.0.0 and `platforms/android-34`. The script signs with `.moddeck.keystore`
(alias `moddeck`, password `android`) so every release installs over the previous one.

CI does the same on every `v*` tag through `.github/workflows/release.yml` and attaches
`ModDeck.apk` to the release.

## Reporting

**LOGS → REPORT** builds a report with the device, app version, mods folder, installed mods and the
recent log. With a fine-grained GitHub token saved in SETUP (Issues: write) it is filed automatically;
without one it opens the GitHub composer pre-filled.
