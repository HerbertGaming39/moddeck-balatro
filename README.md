# ModDeck

An Android mod browser, installer and launcher for **Balatro**.

ModDeck lists Balatro mods from GameBanana and GitHub, downloads one when you tap INSTALL, unpacks it straight into the Mods folder of your modded Balatro build, and gives you a LAUNCH button.

## Requirements

- Android 8.0 (API 26) or newer.
- A **modded** Balatro build. The Play Store build cannot load mods, so ModDeck looks for:
  - `com.unofficial.balatro`
  - `com.playstack.balatro.android.mod`
  - `com.playstack.balatro.android`
  - `com.playstack.balatro`
- "All files access" permission, because mods live in `Android/data/<package>/files/...` which normal storage permissions do not cover.

## Install

Download `ModDeck.apk` from the [latest release](../../releases/latest) and open it on the device.

## How it works

- **GameBanana** tab: reads the mod list of the Balatro game page (game id `21356`) from the public `apiv11` API, newest file per mod is installed.
- **GitHub** tab: searches repositories mentioning `balatro`, prefers a `.zip` release asset, then the release zipball, then the branch archive.
- **Installer**: strips a single wrapper folder from the archive (so `LayerMod-1.0/LayerMod.json` becomes `Mods/LayerMod/LayerMod.json`), skips `__MACOSX`, `.DS_Store` and `..` entries.
- **Mods folder**: existing candidates are preferred; tap the status line to pick another path or type a custom one. The MODS button lists and removes installed mods.

## Build

No Gradle and no AndroidX: plain Java plus the platform SDK, built with `aapt2 -> javac -> d8 -> zipalign -> apksigner`.

```sh
SDK=/path/to/android-sdk JAVA_HOME=/path/to/jdk bash build.sh
```

Needs build-tools 34.0.0 and `platforms/android-34`. The debug keystore is generated on first build.

## Status

Version 1.0. The APK builds and is signed, and the archive-to-Mods-folder extraction was verified on real mod zips. The app itself has **not** been run on a phone or emulator yet, so folder access and the UI are untested on device.
