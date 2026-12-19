#!/usr/bin/env bash
# Measures frame jank on the TV while scripting D-pad navigation on the home screen.
# Usage: tools/jank.sh [package]   (app must already be installed)
#        FAST=1 tools/jank.sh       (keys ~12 per second, like holding the D-pad down)
set -euo pipefail
ADB="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}/platform-tools/adb"
PKG="${1:-dk.simon.plexhome}"
S="$("$ADB" devices | awk 'NR > 1 && $2 == "device" && $1 ~ /:[0-9]+$/ { print $1; exit }')"
STEP=0.35; [[ "${FAST:-}" == 1 ]] && STEP=0.02
k() { "$ADB" -s "$S" shell input keyevent "$@"; sleep "$STEP"; }
"$ADB" -s "$S" shell input keyevent WAKEUP
"$ADB" -s "$S" shell am force-stop "$PKG"
"$ADB" -s "$S" shell am start -n "$PKG/dk.simon.plexhome.MainActivity" >/dev/null
sleep 9   # let the home screen load fully
"$ADB" -s "$S" shell dumpsys gfxinfo "$PKG" reset >/dev/null
for _ in 1 2 3 4 5 6; do k DPAD_RIGHT; done
for _ in 1 2 3 4 5 6; do k DPAD_DOWN; k DPAD_RIGHT; k DPAD_RIGHT; done
for _ in 1 2 3 4 5 6; do k DPAD_UP; done
"$ADB" -s "$S" shell dumpsys gfxinfo "$PKG" | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" | grep -v legacy || true
