#!/usr/bin/env bash
#
# ChessCraft offline APK builder.
#
# The sandbox has no Android SDK, so the APK is assembled with the exact same
# components Android's build pipeline uses, driven directly:
#   aapt2 (compile/link resources) -> kotlinc-jvm (Kotlin) -> ecj (if Java present)
#   -> d8 (dex) -> zipalign (if present) -> apksigner (debug v2+v3 signature)
#
# Everything is reproducible and offline; the Android debug keystore ships with the
# toolchain. A release build with real signing credentials is intentionally NOT
# produced here — we never invent signing secrets (see README.md).
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

TOOLCHAIN="${CHESSCRAFT_TOOLCHAIN:-$HOME/.cache/android-toolchain/node_modules}"
MINAPK="$TOOLCHAIN/@drxiaozhi/minapk/tools"
AAPT2="$TOOLCHAIN/aaptjs3/bin/x64/linux/aapt2"
D8="$MINAPK/d8.jar"
ANDROID_JAR="$MINAPK/android.jar"
SIGNER="$MINAPK/apksigner.jar"
DEBUG_KEYSTORE="$MINAPK/debug.keystore"
KOTLINC="${CHESSCRAFT_KOTLINC:-$HOME/.cache/android-toolchain/node_modules/kotlin-compiler/bin/kotlinc}"
KOTLIN_STDLIB="$TOOLCHAIN/kotlin-compiler/lib/kotlin-stdlib.jar"
JAVA_BIN="${CHESSCRAFT_JAVA:-/usr/local/lib/python3.11/dist-packages/jdk4py/java-runtime/bin/java}"

VERSION_NAME="1.0"
VERSION_CODE=1
PACKAGE_ID="com.chesscraft.app"
OUT_DIR="$REPO_ROOT/releases"
WORK_DIR="${TMPDIR:-/tmp}/chesscraft_apk_build"
APK_UNSIGNED="$WORK_DIR/chesscraft-unsigned.apk"
APK_SIGNED="$OUT_DIR/ChessCraft-v${VERSION_NAME}-debug.apk"

echo "==> ChessCraft APK build (offline pipeline)"
echo "    toolchain: $TOOLCHAIN"

for bin in "$AAPT2" "$D8" "$ANDROID_JAR" "$SIGNER" "$DEBUG_KEYSTORE" "$KOTLINC" "$JAVA_BIN"; do
    if [ ! -f "$bin" ] && [ ! -x "$bin" ]; then
        echo "FATAL: missing toolchain piece: $bin" >&2
        exit 1
    fi
done
export JAVA_HOME="$(dirname "$(dirname "$JAVA_BIN")")"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf "$WORK_DIR"
mkdir -p "$WORK_DIR" "$OUT_DIR"

echo "==> [1/6] Compiling resources with aapt2"
"$AAPT2" compile --dir app/src/main/res -o "$WORK_DIR/res.zip"

echo "==> [2/6] Linking resources into APK shell (package $PACKAGE_ID)"
"$AAPT2" link \
    -o "$APK_UNSIGNED" \
    -I "$ANDROID_JAR" \
    --manifest app/src/main/AndroidManifest.xml \
    --java "$WORK_DIR/gen" \
    -A app/src/main/assets \
    -R "$WORK_DIR/res.zip" \
    --auto-add-overlay \
    --min-sdk-version 26 \
    --target-sdk-version 34 \
    --version-code "$VERSION_CODE" \
    --version-name "$VERSION_NAME" \
    -0 png \
    -0 wav

echo "==> [3/6] Compiling Kotlin sources (app + core)"
find core/src/main/kotlin app/src/main/kotlin -name '*.kt' > "$WORK_DIR/sources.txt"
"$KOTLINC" \
    -J-Xmx2g \
    -jvm-target 11 \
    -no-stdlib \
    -no-reflect \
    -cp "$ANDROID_JAR:$KOTLIN_STDLIB" \
    -d "$WORK_DIR/classes" \
    @"$WORK_DIR/sources.txt"

echo "==> [4/6] Dexing with d8"
CLASS_FILES=$(find "$WORK_DIR/classes" -name '*.class')
mkdir -p "$WORK_DIR/dex"
"$JAVA_BIN" -cp "$D8" com.android.tools.r8.D8 \
    --release \
    --min-api 26 \
    --lib "$ANDROID_JAR" \
    --output "$WORK_DIR/dex" \
    "$KOTLIN_STDLIB" \
    $CLASS_FILES

echo "==> [5/6] Injecting dex and signing (debug keystore, v2+v3)"
mkdir -p "$WORK_DIR/apk-contents"
cd "$WORK_DIR/apk-contents"
unzip -q -o "$APK_UNSIGNED"
cp "$WORK_DIR/dex/classes.dex" .
rm -f "$APK_SIGNED"
cd "$WORK_DIR/apk-contents"
rm -f "$APK_SIGNED"
zip -q -r -X "$APK_SIGNED" . -x 'META-INF/*.SF' 'META-INF/*.RSA' 'META-INF/*.MF' 'META-INF/CERT.*'
cd "$WORK_DIR"
cp "$APK_SIGNED" "$WORK_DIR/presigned.apk"
rm -f "$APK_SIGNED"
"$JAVA_BIN" -jar "$SIGNER" sign \
    --ks "$DEBUG_KEYSTORE" \
    --ks-pass pass:android \
    --ks-key-alias androiddebugkey \
    --key-pass pass:android \
    --out "$APK_SIGNED" \
    --v1-signing-enabled false \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    "$WORK_DIR/presigned.apk"

echo "==> [6/6] Verifying signature"
"$JAVA_BIN" -jar "$SIGNER" verify --verbose --print-certs "$APK_SIGNED"

echo ""
echo "APK:     $APK_SIGNED"
echo "SIZE:    $(stat -c%s "$APK_SIGNED") bytes"
echo "SHA256:  $(sha256sum "$APK_SIGNED" | awk '{print $1}')"
