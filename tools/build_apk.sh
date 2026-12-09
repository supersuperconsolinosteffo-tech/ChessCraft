#!/usr/bin/env bash
#
# ChessCraft offline APK builder.
#
# The sandbox has no Android SDK, so the APK is assembled with the same components
# Android's build pipeline uses, driven directly:
#   aapt2 (compile/link resources)  -> qa/pack_apk.py (alignment-aware repack)
#   -> kotlinc-jvm (Kotlin)         -> d8 (dex)
#   -> qa/verify_apk.py (structure) -> apksigner (debug v2+v3 signature)
#
# Layout rules enforced before signing (see qa/pack_apk.py):
#   * resources.arsc is stored UNCOMPRESSED with 4-byte aligned data offset
#     (hard requirement on API 30+);
#   * every stored entry keeps a 4-byte aligned data offset;
#   * the aapt2 base layout is preserved — no lossy unzip/re-zip of the whole archive.
#
# Everything is reproducible and offline; the Android debug keystore ships with the
# toolchain. A release build with real signing credentials is intentionally NOT
# produced here — we never invent signing secrets (see README.md).
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

# Toolchain location: prefer $CHESSCRAFT_TOOLCHAIN, then the conventional cache path.
if [ -n "${CHESSCRAFT_TOOLCHAIN:-}" ]; then
    TOOLCHAIN="$CHESSCRAFT_TOOLCHAIN"
elif [ -d "$HOME/.cache/android-toolchain/node_modules" ]; then
    TOOLCHAIN="$HOME/.cache/android-toolchain/node_modules"
else
    TOOLCHAIN="/tmp/toolchain/node_modules"
fi
MINAPK="$TOOLCHAIN/@drxiaozhi/minapk/tools"
AAPT2="$TOOLCHAIN/aaptjs3/bin/x64/linux/aapt2"
D8="$MINAPK/d8.jar"
ANDROID_JAR="$MINAPK/android.jar"
SIGNER="$MINAPK/apksigner.jar"
DEBUG_KEYSTORE="$MINAPK/debug.keystore"
KOTLINC="${CHESSCRAFT_KOTLINC:-$TOOLCHAIN/kotlin-compiler/bin/kotlinc}"
KOTLIN_STDLIB="$TOOLCHAIN/kotlin-compiler/lib/kotlin-stdlib.jar"
JAVA_BIN="${CHESSCRAFT_JAVA:-/usr/local/lib/python3.11/dist-packages/jdk4py/java-runtime/bin/java}"
PYTHON="${CHESSCRAFT_PYTHON:-python3}"

VERSION_NAME="1.0"
VERSION_CODE=1
PACKAGE_ID="com.chesscraft.app"
OUT_DIR="$REPO_ROOT/releases"
WORK_DIR="${TMPDIR:-/tmp}/chesscraft_apk_build"
APK_UNSIGNED="$WORK_DIR/chesscraft-unsigned.apk"
APK_PACKED="$WORK_DIR/chesscraft-packed.apk"
APK_SIGNED="$OUT_DIR/ChessCraft-v${VERSION_NAME}-debug.apk"

echo "==> ChessCraft APK build (offline pipeline)"
echo "    toolchain: $TOOLCHAIN"

for bin in "$AAPT2" "$D8" "$ANDROID_JAR" "$SIGNER" "$DEBUG_KEYSTORE" "$KOTLINC" "$JAVA_BIN" qa/pack_apk.py qa/verify_apk.py; do
    if [ ! -f "$bin" ] && [ ! -x "$bin" ]; then
        echo "FATAL: missing toolchain piece: $bin" >&2
        exit 1
    fi
done
export JAVA_HOME="$(dirname "$(dirname "$JAVA_BIN")")"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf "$WORK_DIR"
mkdir -p "$WORK_DIR" "$OUT_DIR"

echo "==> [1/7] Compiling resources with aapt2"
"$AAPT2" compile --dir app/src/main/res -o "$WORK_DIR/res.zip"

echo "==> [2/7] Linking resources into APK shell (package $PACKAGE_ID)"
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

echo "==> [3/7] Compiling Kotlin sources (app + core)"
find core/src/main/kotlin app/src/main/kotlin -name '*.kt' > "$WORK_DIR/sources.txt"
"$KOTLINC" \
    -J-Xmx2g \
    -jvm-target 11 \
    -no-stdlib \
    -no-reflect \
    -cp "$ANDROID_JAR:$KOTLIN_STDLIB" \
    -d "$WORK_DIR/classes" \
    @"$WORK_DIR/sources.txt"

echo "==> [4/7] Dexing with d8"
CLASS_FILES=$(find "$WORK_DIR/classes" -name '*.class')
mkdir -p "$WORK_DIR/dex"
"$JAVA_BIN" -cp "$D8" com.android.tools.r8.D8 \
    --release \
    --min-api 26 \
    --lib "$ANDROID_JAR" \
    --output "$WORK_DIR/dex" \
    "$KOTLIN_STDLIB" \
    $CLASS_FILES

echo "==> [5/7] Repacking APK with alignment-aware packer (resources.arsc stays stored + 4-byte aligned)"
"$PYTHON" qa/pack_apk.py "$APK_UNSIGNED" "$WORK_DIR/dex/classes.dex" "$APK_PACKED"

echo "==> [6/7] Verifying APK structure before signing"
"$PYTHON" qa/verify_apk.py "$APK_PACKED"

echo "==> [7/7] Signing (debug keystore, v2+v3) and verifying"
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
    "$APK_PACKED"

"$JAVA_BIN" -jar "$SIGNER" verify --verbose --print-certs "$APK_SIGNED"
"$PYTHON" qa/verify_apk.py "$APK_SIGNED"

echo ""
echo "APK:     $APK_SIGNED"
echo "SIZE:    $(stat -c%s "$APK_SIGNED") bytes"
echo "SHA256:  $(sha256sum "$APK_SIGNED" | awk '{print $1}')"
