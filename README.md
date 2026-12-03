# ModDeck

An Android mod browser, installer and launcher for **Balatro**.

ModDeck lists Balatro mods from GameBanana, GitHub and Thunderstore, and when you tap INSTALL it downloads the archive and unpacks it straight into the Mods folder of your modded Balatro build. A LAUNCH button starts the game.

## Requirements

- Android 8.0 (API 26) or newer.
- A **modded** Balatro build - the Play Store build cannot load mods. ModDeck looks for:
  - `com.unofficial.balatro`
  - `com.playstack.balatro.android.mod`
  - `com.playstack.balatro.android`
  - `com.playstack.balatro`
- "All files access" permission, because mods live under `Android/data/<package>/files/...` which normal storage permissions do not cover.

## Install

Grab `ModDeck.apk` from the [latest release](https://github.com/HerbertGaming39/moddeck-balatro/releases/latest) and open it on the device. Every release is built and attached by GitHub Actions (`.github/workflows/release.yml`).

Or build it yourself:

```sh
SDK=/path/to/android-sdk JAVA_HOME=/path/to/jdk bash build.sh
```

That writes a signed `ModDeck.apk` next to `build.sh`. Both routes use the `.moddeck.keystore` in this repo, so a release APK and your own build can be installed over each other.

## How it works

- **GameBanana** tab: reads the Balatro game page (game id `21356`) from the public `apiv11` API and installs the newest file of the chosen mod.
- **GitHub** tab: searches repositories mentioning `balatro`, prefers a `.zip` release asset, then the release zipball, then the branch archive.
- **Thunderstore** tab: reads the whole `balatro` community catalogue (`/c/balatro/api/v1/package/`, ~240 packages) in one request, then searches it locally; INSTALL downloads the newest version into `Mods/<Package>`.
- **Installer**: strips a single wrapper folder, so `LayerMod-1.0/LayerMod.json` lands as `Mods/LayerMod/LayerMod.json`; skips `__MACOSX`, `.DS_Store` and `..` entries. Thunderstore packages are already flat (`manifest.json` + `.lua`), so they land as-is.
- **Mods folder**: existing candidates are preferred. Tap the status line to pick another path or type a custom one; the MODS button lists and removes installed mods.

## Look

Styled after the game: felt-green table, cream card stock for the list, thick ink outlines, red for actions, gold for numbers and a blue/red/gold stripe on each row showing where the mod comes from.

## Build

No Gradle and no AndroidX - plain Java against the platform SDK, built with `aapt2 -> javac -> d8 -> zipalign -> apksigner`.

Needs build-tools 34.0.0 and `platforms/android-34`. The `.moddeck.keystore` in the repo root is a throwaway debug key (password `android`), committed so CI and local builds sign with the same identity.

## Status

Version 1.2. The APK builds and is signed, and the archive-to-Mods-folder extraction was verified on real mod zips. The Thunderstore catalogue parsing and download URLs were checked against the live API (243 packages). The app itself has not been run on a phone or emulator yet, so the UI and folder access are untested on device.
