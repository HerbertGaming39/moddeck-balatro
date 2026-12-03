#!/usr/bin/env bash
# Builds ModDeck.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
set -euo pipefail

cd "$(dirname "$0")"

SDK="${SDK:-/tmp/sdk/android-sdk}"
JAVA_HOME="${JAVA_HOME:-/tmp/sdk/jdk}"
export PATH="$JAVA_HOME/bin:$PATH"
BUILD_TOOLS="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"
OUT="build"

if [ ! -x "$BUILD_TOOLS/aapt2" ]; then
  echo "Android build-tools not found at $BUILD_TOOLS (set SDK=...)" >&2
  exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/gen"

echo "== aapt2 compile"
"$BUILD_TOOLS/aapt2" compile --dir res -o "$OUT/res.zip"

echo "== aapt2 link"
"$BUILD_TOOLS/aapt2" link \
  -o "$OUT/base.apk" \
  -I "$PLATFORM" \
  --manifest AndroidManifest.xml \
  "$OUT/res.zip" \
  --java "$OUT/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 1 \
  --version-name 1.0

echo "== javac"
find src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$PLATFORM" -cp "$PLATFORM" \
  -d "$OUT/classes" "@$OUT/sources.txt" -Xlint:-options

echo "== d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BUILD_TOOLS/d8" --lib "$PLATFORM" --min-api 26 --output "$OUT/dex" @"$OUT/classes.txt"

echo "== package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j "../unsigned.apk" classes.dex)

echo "== zipalign"
"$BUILD_TOOLS/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f "$OUT/moddeck.keystore" ]; then
  echo "== keystore"
  "$JAVA_HOME/bin/keytool" -genkeypair -v \
    -keystore "$OUT/moddeck.keystore" \
    -storepass android -keypass android \
    -alias moddeck -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Mod Deck, O=Mod Deck, C=US" >/dev/null 2>&1
fi

echo "== sign"
"$BUILD_TOOLS/apksigner" sign \
  --ks "$OUT/moddeck.keystore" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias moddeck \
  --out ModDeck.apk "$OUT/aligned.apk"

"$BUILD_TOOLS/apksigner" verify --print-certs ModDeck.apk | head -3
ls -lh ModDeck.apk
