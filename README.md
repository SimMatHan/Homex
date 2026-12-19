# Plex Home

A personal, sideloaded Google TV app that acts as a custom home screen on top of a Plex Media Server.
It browses the library, recommends titles from watch history, and hands playback off to the official
Plex app (with an internal Media3 player as fallback).

See `PROMPT.md` for the full project brief and phase plan.

## Status

- [x] Phase 0 – environment and "Hello TV"
- [ ] Phase 1 – Plex login and server connection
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

1. Enable developer options on the TV: *Settings → System → About* → click *Android TV OS build* 7 times.
2. Enable *Settings → System → Developer options → USB debugging*.
3. Connect over Wi-Fi:
   ```bash
   adb connect <TV-IP>:5555
   ```
   Accept the dialog on the TV. If that fails, use *Wireless debugging → Pair device with pairing code*
   and `adb pair <IP>:<pair-port>` followed by `adb connect <IP>:<port>`.
4. Install or update:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## Logs

All app logging uses the tag `PlexHome`:

```bash
adb logcat -s PlexHome
```

## Tools

- `tools/make_banner.swift` regenerates the 320×180 dp launcher banner:
  `swift tools/make_banner.swift app/src/main/res/drawable-xhdpi/banner.png`
