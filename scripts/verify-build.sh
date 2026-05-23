#!/usr/bin/env bash
# Verify the project compiles, runs unit tests, and produces a debug APK.
# Run this after Android Studio installs (so the SDK is in place).

set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$PROJECT_ROOT"

# Auto-detect Android SDK
SDK_CANDIDATES=(
  "$HOME/Library/Android/sdk"
  "$HOME/Library/Android/Sdk"
  "/Applications/Android Studio.app/Contents/sdk"
)
for c in "${SDK_CANDIDATES[@]}"; do
  if [ -d "$c" ]; then SDK_DIR="$c"; break; fi
done

if [ -z "${SDK_DIR:-}" ]; then
  cat <<EOF
[!] Android SDK not found. After opening Android Studio for the first time,
    it will prompt you to install the SDK. Default location:
        ~/Library/Android/sdk
    Re-run this script after that completes.
EOF
  exit 1
fi

echo "[i] Android SDK: $SDK_DIR"

# Auto-pick a JDK 17+ (AGP 8.7 requirement). Prefer Homebrew openjdk.
JDK_CANDIDATES=(
  "/opt/homebrew/Cellar/openjdk/24.0.1/libexec/openjdk.jdk/Contents/Home"
  "$HOME/Library/Java/JavaVirtualMachines/openjdk-24.0.2+12-54/Contents/Home"
  "/Library/Java/JavaVirtualMachines/jdk-22.jdk/Contents/Home"
  "/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home"
)
for c in "${JDK_CANDIDATES[@]}"; do
  if [ -d "$c" ]; then JAVA_HOME="$c"; break; fi
done

if [ -z "${JAVA_HOME:-}" ]; then
  echo "[!] No suitable JDK found (need 17+). Install with: brew install --cask temurin@17"
  exit 1
fi
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
echo "[i] JAVA_HOME: $JAVA_HOME"
java -version

# Write local.properties (Android Gradle Plugin needs sdk.dir)
cat > local.properties <<EOF
sdk.dir=$SDK_DIR
EOF
echo "[i] Wrote local.properties"

# Bootstrap the gradle wrapper if missing.
if [ ! -x "./gradlew" ]; then
  echo "[i] Generating gradle wrapper..."
  if command -v gradle >/dev/null; then
    gradle wrapper --gradle-version 8.11.1 --distribution-type bin
  else
    echo "[!] gradle not on PATH. Open the project in Android Studio once — it"
    echo "    will create the wrapper for you. Then re-run this script."
    exit 1
  fi
fi

echo "[i] Running unit tests..."
./gradlew :feature_pdf_generator:testDebugUnitTest :feature_omr:testDebugUnitTest --no-daemon

echo "[i] Building debug APK..."
./gradlew :app:assembleDebug --no-daemon

APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK" ]; then
  echo
  echo "[OK] APK built: $APK ($(du -h "$APK" | cut -f1))"
  echo "     Install with: adb install -r $APK"
else
  echo "[!] APK not produced — check Gradle output above"
  exit 1
fi
