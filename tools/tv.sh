#!/usr/bin/env bash
# Helper for the Chromecast with Google TV over wireless debugging.
# The connect port changes whenever the TV reboots or wireless debugging is toggled,
# so we discover it via mDNS instead of hard-coding it.
#
#   tools/tv.sh connect           # find the TV via mDNS and adb connect
#   tools/tv.sh pair <code>       # pair (TV: Wireless debugging → Pair device with pairing code)
#   tools/tv.sh install           # build optimized (R8) APK, install and launch
#   tools/tv.sh install-debug     # same with the debug build (much slower UI on the TV)
#   tools/tv.sh logs              # adb logcat -s PlexHome
set -euo pipefail

ADB="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}/platform-tools/adb"
APP_ID="dk.simon.plexhome"
cd "$(dirname "$0")/.."

mdns_addr() { # $1 = service type, e.g. _adb-tls-connect._tcp
  "$ADB" mdns services 2>/dev/null | awk -v t="$1" '$2 == t { print $3; exit }'
}

serial() {
  local addr
  # Prefer a device that is already connected (mDNS adverts can stop while the TV dozes).
  addr="$("$ADB" devices | awk 'NR > 1 && $2 == "device" && $1 ~ /:[0-9]+$/ { print $1; exit }')"
  [[ -n "$addr" ]] || addr="$(mdns_addr _adb-tls-connect._tcp)"
  [[ -n "$addr" ]] || { echo "TV not found. Is wireless debugging enabled on the TV?" >&2; exit 1; }
  echo "$addr"
}

case "${1:-}" in
  pair)
    code="${2:?usage: tools/tv.sh pair <6-digit code>}"
    addr="$(mdns_addr _adb-tls-pairing._tcp)"
    [[ -n "$addr" ]] || { echo "Pairing dialog not found. Open it on the TV first." >&2; exit 1; }
    "$ADB" pair "$addr" "$code"
    ;;
  connect)
    "$ADB" connect "$(serial)"
    ;;
  install|install-debug)
    variant=release; task=assembleRelease
    [[ "$1" == install-debug ]] && { variant=debug; task=assembleDebug; }
    s="$(serial)"
    "$ADB" connect "$s" >/dev/null 2>&1 || true
    ./gradlew "$task" --console=plain -q
    "$ADB" -s "$s" install -r "app/build/outputs/apk/$variant/app-$variant.apk"
    "$ADB" -s "$s" shell am start -n "$APP_ID/.MainActivity"
    ;;
  logs)
    "$ADB" -s "$(serial)" logcat -s PlexHome
    ;;
  *)
    sed -n '2,11p' "$0"
    exit 1
    ;;
esac
