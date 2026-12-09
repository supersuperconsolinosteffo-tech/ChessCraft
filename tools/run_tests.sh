#!/usr/bin/env bash
#
# Compile the pure-Kotlin core (chess rules, AI, animation engine) and run the
# automated JVM test suite. No network access required.
#
#   tools/run_tests.sh            # run all tests
#   tools/run_tests.sh --qa       # additionally render QA frames (see qa/)
#
set -euo pipefail
cd "$(dirname "$0")/.."

# Toolchain location: $CHESSCRAFT_TOOLCHAIN, else the conventional cache path,
# else /tmp/toolchain (where tools/setup_toolchain.sh installs it by default).
TOOLCHAIN="${CHESSCRAFT_TOOLCHAIN:-$HOME/.cache/android-toolchain/node_modules}"
if [[ ! -x "$TOOLCHAIN/kotlin-compiler/bin/kotlinc-jvm" && -d /tmp/toolchain/node_modules ]]; then
  TOOLCHAIN=/tmp/toolchain/node_modules
fi
KOTLINC="$TOOLCHAIN/kotlin-compiler/bin/kotlinc-jvm"
STDLIB="$TOOLCHAIN/kotlin-compiler/lib/kotlin-stdlib.jar"
export JAVA_HOME="${CHESSCRAFT_JAVA_HOME:-/usr/local/lib/python3.11/dist-packages/jdk4py/java-runtime}"
JAVA="$JAVA_HOME/bin/java"

if [[ ! -x "$KOTLINC" ]]; then
  echo "kotlin-compiler not found at $KOTLINC" >&2
  echo "Bootstrap with: bash tools/setup_toolchain.sh" >&2
  exit 1
fi

rm -rf build/core build/test
mkdir -p build/core build/test

echo ">>> Compiling core rules/AI/animation engine..."
"$KOTLINC" -jvm-target 11 -no-stdlib -no-reflect -cp "$STDLIB" \
  core/src/main/kotlin -d build/core

echo ">>> Compiling test suite..."
"$KOTLINC" -jvm-target 11 -no-stdlib -no-reflect -cp "build/core:$STDLIB" \
  core/src/test/kotlin -d build/test

echo ">>> Running tests..."
"$JAVA" -Xmx512m -cp "build/test:build/core:$STDLIB" com.chesscraft.core.AllTestsKt
