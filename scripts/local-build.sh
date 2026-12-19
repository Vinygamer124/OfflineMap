#!/usr/bin/env bash
# Local build (Linux/macOS/Termux-proot with JDK 21, Android SDK + NDK 28.2.13676358, CMake 3.25+).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
bash "$ROOT/scripts/prepare.sh"
cd "$ROOT/core/android"
chmod +x gradlew
./gradlew assembleRelease -Parm64 --no-daemon
echo "APK: $(ls "$ROOT"/core/android/app/build/outputs/apk/release/*.apk)"
