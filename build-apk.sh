#!/bin/bash
# Build LeoIPTV-v3.0.apk (versionCode 6 / versionName 3.0) — manual aapt2/javac/d8, Java only
set -e
cd "$(dirname "$0")"
ROOT="$PWD"

# Toolchain discovery: the sibling layout (../jdk, ../sdk, ../debug.keystore)
# wins when present; otherwise fall back to the standard JAVA_HOME /
# ANDROID_HOME / ~/.android locations (see README).
JDK_DIR="$ROOT/../jdk"
[ -d "$JDK_DIR/bin" ] || JDK_DIR="${JAVA_HOME:-}"
if [ -n "$JDK_DIR" ]; then
  export PATH="$JDK_DIR/bin:$PATH"
  export JAVA_HOME="$JDK_DIR"
fi
SDK_DIR="$ROOT/../sdk"
[ -d "$SDK_DIR/build-tools/34.0.0" ] || SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"

BT="$SDK_DIR/build-tools/34.0.0"
PLAT="$SDK_DIR/platforms/android-34/android.jar"
APP="$ROOT/app"
OUT="$ROOT/build/out"
KEYSTORE="$ROOT/../debug.keystore"
[ -f "$KEYSTORE" ] || KEYSTORE="${LEO_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
APK_NAME="LeoIPTV-v3.0.apk"
VER_CODE=6
VER_NAME="3.0"

if [ -z "$SDK_DIR" ] || [ ! -x "$BT/aapt2" ] || [ ! -f "$PLAT" ]; then
  echo "Android SDK (build-tools/34.0.0 + platforms/android-34) not found." >&2
  echo "Set ANDROID_HOME to your SDK directory, or place the SDK at ../sdk (see README)." >&2
  exit 1
fi
command -v javac >/dev/null 2>&1 || { echo "javac not found: set JAVA_HOME to a JDK directory, or place a JDK at ../jdk (Temurin 17 works)." >&2; exit 1; }
command -v zip >/dev/null 2>&1 || { echo "zip utility not found: install zip (e.g. apt install zip) and retry." >&2; exit 1; }
if [ ! -f "$KEYSTORE" ]; then
  echo "No debug keystore found; creating the standard Android debug keystore at $KEYSTORE"
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" \
    -keyalg RSA -keysize 2048 -validity 10000
fi

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir "$APP/res" -o "$OUT/compiled-res.zip"

echo "== aapt2 link =="
"$BT/aapt2" link -o "$OUT/base.apk" \
  -I "$PLAT" \
  --manifest "$APP/AndroidManifest.xml" \
  --java "$OUT/gen" \
  "$OUT/compiled-res.zip" \
  --min-sdk-version 24 \
  --target-sdk-version 34 \
  --version-code "$VER_CODE" \
  --version-name "$VER_NAME"

echo "== javac =="
SOURCES=()
while IFS= read -r -d '' f; do SOURCES+=("$f"); done < <(find "$APP/java" "$OUT/gen" -name "*.java" -print0)
javac -encoding UTF-8 -source 8 -target 8 -parameters -nowarn -cp "$PLAT" -d "$OUT/classes" "${SOURCES[@]}"

echo "== d8 =="
CLASSES=()
while IFS= read -r -d '' f; do CLASSES+=("$f"); done < <(find "$OUT/classes" -name "*.class" -print0)
"$BT/d8" --lib "$PLAT" --min-api 24 --output "$OUT/dex" "${CLASSES[@]}"

echo "== package dex =="
cp "$OUT/base.apk" "$OUT/app.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/app.apk" classes.dex)

echo "== zipalign =="
"$BT/zipalign" -f 4 "$OUT/app.apk" "$OUT/app-aligned.apk"

echo "== apksigner (v1+v2+v3) =="
"$BT/apksigner" sign \
  --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT/$APK_NAME" "$OUT/app-aligned.apk"

echo "== verify =="
"$BT/apksigner" verify --print-certs "$OUT/$APK_NAME"
"$BT/zipalign" -c 4 "$OUT/$APK_NAME" && echo "zipalign: OK"
echo "== badging =="
"$BT/aapt" dump badging "$OUT/$APK_NAME"
echo "BUILD OK: $OUT/$APK_NAME"
ls -la "$OUT/$APK_NAME"
