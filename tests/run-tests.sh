#!/bin/bash
# Plain-JVM regression tests for LeoIPTV pure logic (no emulator, no network).
# Compiles the Android-free subset of app classes against android.jar and
# runs LeoTests. android.jar is only needed to satisfy the compiler/class
# loader; tests never call stubbed Android APIs.
set -e
cd "$(dirname "$0")/.."

JAVAC=""
for c in "${JAVA_HOME:+$JAVA_HOME/bin/javac}" "$(command -v javac)" "$PWD/../jdk/bin/javac" "$HOME/jdks/jdk17/bin/javac" "$HOME/android-build/jdk/bin/javac"; do
    if [ -n "$c" ] && [ -x "$c" ]; then JAVAC="$c"; break; fi
done
[ -n "$JAVAC" ] || { echo "javac not found (set JAVA_HOME or install a JDK)"; exit 1; }

JAR=""
for c in "$PWD/../sdk/platforms/android-34/android.jar" "$HOME/Android/Sdk/platforms/android-34/android.jar"; do
    if [ -f "$c" ]; then JAR="$c"; break; fi
done
[ -n "$JAR" ] || { echo "android.jar (platform 34) not found"; exit 1; }

JAVA_BIN="$(dirname "$JAVAC")/java"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT/classes"
SRC="app/java/com/leo/iptv/Api.java app/java/com/leo/iptv/Item.java app/java/com/leo/iptv/Profile.java app/java/com/leo/iptv/PlaylistParser.java app/java/com/leo/iptv/ProgressStore.java app/java/com/leo/iptv/DataCache.java app/java/com/leo/iptv/LogoCache.java tests/LeoTests.java"
"$JAVAC" -encoding UTF-8 -cp "$JAR" -d "$OUT/classes" $SRC
"$JAVA_BIN" -cp "$OUT/classes:$JAR" com.leo.iptv.LeoTests
