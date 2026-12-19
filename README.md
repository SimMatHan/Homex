# Plex Home

A personal, sideloaded Google TV app that acts as a custom home screen on top of a Plex Media Server.
It browses the library, recommends titles from watch history, and hands playback off to the official
Plex app (with an internal Media3 player as fallback).

See `PROMPT.md` for the full project brief and phase plan.

## Status

- [x] Phase 0 – environment and "Hello TV"
- [x] Phase 1 – Plex login and server connection
- [ ] Phase 2 – home and detail screens
- [ ] Phase 3 – hand-off to the Plex app
- [ ] Phase 4 – internal player
- [ ] Phase 5 – recommendations
- [ ] Phase 6 – Google TV Watch Next (experimental)
- [ ] Phase 7 – polish

## Toolchain (macOS, no Android Studio)

Installed with Homebrew:

```bash
brew install openjdk@17 gradle
brew install --cask android-commandlinetools
sdkmanager --install "platform-tools" "build-tools;37.0.0" "platforms;android-37.2"
```

Environment (in `~/.zshrc`):

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
```

`local.properties` (not committed) must contain `sdk.dir=<ANDROID_HOME>`.

## Build and test

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`.

## Install on the TV

Target device: Chromecast with Google TV (4K, `sabrina`), Android TV OS 14 (API 34).
It uses **wireless debugging** (pairing code), not the classic `adb connect <ip>:5555`.

One-time setup:

1. *Settings → System → About* → click *Android TV OS build* 7 times.
2. *Settings → System → Developer options → Wireless debugging* → **Enabled**
   (tick "Always allow on this network").
3. Choose *Pair device with pairing code*, keep the dialog open and run:
   ```bash
   tools/tv.sh pair <6-digit code>
   ```

Day to day (the connect port changes after a reboot; the script finds it via mDNS):

```bash
tools/tv.sh install   # build, install and launch
tools/tv.sh logs      # adb logcat -s PlexHome
```

## Logs

All app logging uses the tag `PlexHome`:

```bash
adb logcat -s PlexHome
```

## Tools

- `tools/make_banner.swift` regenerates the 320×180 dp launcher banner:
  `swift tools/make_banner.swift app/src/main/res/drawable-xhdpi/banner.png`

## Recording fixtures

API code is written against recorded responses in `app/src/test/resources/fixtures/`, anonymised
before commit (no tokens, IPs, machine ids, names or e-mails). For recording, a dev login token lives in
`.dev/token` (git-ignored). Create one by POSTing to `https://plex.tv/api/v2/pins`, linking the code on
plex.tv/link and polling `GET /api/v2/pins/{id}` until `authToken` is set.
