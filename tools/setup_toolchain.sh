#!/usr/bin/env bash
#
# Reproducible bootstrap of the offline Android build toolchain.
# Installs into ${1:-$HOME/.cache/android-toolchain} (or /tmp/toolchain when $1 == "/tmp"):
#   - npm: @drxiaozhi/minapk@0.5.1 (android.jar, d8, apksigner, debug.keystore),
#          aaptjs3 (aapt2 linux x64), kotlin-compiler@1.9.25
#   - pip: jdk4py==21.0.13.1 (OpenJDK 21 JRE; Kotlin 1.9.25 rejects JDK 25's version string,
#          so >=25 must be avoided), androguard==4.1.4
#
# Usage: bash tools/setup_toolchain.sh [target-dir]
set -euo pipefail

TARGET="${1:-$HOME/.cache/android-toolchain}"
mkdir -p "$TARGET"
cd "$TARGET"

if ! command -v npm >/dev/null; then
  echo "FATAL: npm is required to bootstrap the toolchain" >&2
  exit 1
fi

cat > package.json <<'JSON'
{
  "dependencies": {
    "@drxiaozhi/minapk": "0.5.1",
    "aaptjs3": "^2.0.2",
    "kotlin-compiler": "1.9.25"
  }
}
JSON

npm install --no-audit --no-fund
chmod +x node_modules/aaptjs3/bin/x64/linux/aapt2
node_modules/aaptjs3/bin/x64/linux/aapt2 version

pip3 install --break-system-packages "jdk4py==21.0.13.1" "androguard==4.1.4"

echo ""
echo "Toolchain ready at $TARGET/node_modules"
echo "Set CHESSCRAFT_TOOLCHAIN=$TARGET/node_modules to use it,"
echo "or run tools/build_apk.sh (it falls back to /tmp/toolchain)."
