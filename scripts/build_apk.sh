#!/usr/bin/env bash
# Führt :core-Tests aus und baut die Debug-APK. Ergebnis: /home/claude/output/GymTracker-debug.apk
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
GRADLE="gradle"; [ -x ./gradlew ] && GRADLE="./gradlew"
$GRADLE --no-daemon :core:jvmTest
$GRADLE --no-daemon :app:assembleDebug
mkdir -p /home/claude/output
cp app/build/outputs/apk/debug/app-debug.apk /home/claude/output/GymTracker-debug.apk
echo "APK: /home/claude/output/GymTracker-debug.apk"
