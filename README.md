# Homex

*(formerly "Plex Home"; package id `dk.simon.plexhome` kept so installs update in place)*

A personal, sideloaded Google TV app that acts as a custom home screen on top of a Plex Media Server.
It browses the library, recommends titles from watch history, and hands playback off to the official
Plex app (with an internal Media3 player as fallback).

See `PROMPT.md` for the full project brief and phase plan.

## Status

- [x] Phase 0 – environment and "Hello TV"
- [x] Phase 1 – Plex login and server connection
- [x] Phase 2 – home and detail screens
- [x] Phase 3 – hand-off to the Plex app (verified on the TV: all strategies behave as documented)
- [x] Phase 4 – internal player (default playback)
- [x] Phase 5 – recommendations (5a rule-based; 5b Claude API postponed)
- [x] Phase 6 – Google TV Watch Next (experimental: published, but not shown for a sideloaded app)
- [x] UI overhaul: Homex brand, side menu, billboard, Top 10 row, new detail page, search
- [x] Film/Serier: search, filters and sorting over the whole library (paged grid)
- [x] Phase 7 – polish: settings, robustness (offline server, expired token), prefetch, readability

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
tools/tv.sh install   # build optimized release (R8), install and launch
tools/tv.sh install-debug  # debug build – noticeably laggier on the Chromecast
tools/tv.sh logs      # adb logcat -s PlexHome
```

## Updating the app

Pull the latest code and run `tools/tv.sh install` again. `adb install -r` keeps the app's data,
so you stay logged in and keep your settings. Nothing needs to be uninstalled first.

If you ever install a build signed with a different key, Android refuses the update
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`); then `adb uninstall dk.simon.plexhome` and install again
(you will have to log in again).

## Troubleshooting

| Symptom | What to do |
|---|---|
| `tools/tv.sh`: "TV not found" | TV asleep or wireless debugging off. Wake the TV, check *Developer options → Wireless debugging*, then `tools/tv.sh connect`. After a TV reboot the port changes; the script finds it via mDNS. |
| `adb devices` shows `unauthorized` / pairing lost | Pair again: *Wireless debugging → Pair device with pairing code*, then `tools/tv.sh pair <code>`. |
| "Kan ikke få forbindelse til …" in the app | The server does not answer. Homex already retried and asked plex.tv for a new address; it keeps retrying every 30 s. Check that the server is on, or use *Indstillinger → Find forbindelse igen*. |
| Back on the login screen with "Din Plex-login er udløbet" | plex.tv rejected the token (signed out on plex.tv, password change). Log in again with a new code. |
| "… er ikke længere delt med din Plex-konto" | The server owner removed the share. Ask them to share it again, then log in. |
| Posters missing / stale recommendations | *Indstillinger → Ryd cache* (artwork and recommendation caches are rebuilt on demand). |
| UI feels laggy | Make sure the release build is installed (`tools/tv.sh install`, not `install-debug`). |
| Playback hands off to the Plex app unexpectedly | The internal player failed and the next strategy was used; see `tools/tv.sh logs` and *Indstillinger → Afspilning*. |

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

## Performance on the Chromecast

Measured with `tools/jank.sh` (scripted D-pad navigation, `dumpsys gfxinfo`):

| Change | Janky frames | Median frame |
|---|---|---|
| Debug build | 96 % | 350 ms |
| Release build with R8 | 76 % | 85 ms |
| Backdrop drawn into an offscreen layer, smaller artwork | 12 % | 40 ms |
| Smaller cards (more on screen) + focused row pinned to top | 17 % | 42 ms |
| Homex redesign (billboard, menu, Top 10) as first built | 37 % | 61 ms |
| … filled instead of stroked Top 10 numbers | 32 % | 53 ms |
| … smaller backdrop, no hero cross-fade while scrolling | 22 % | 44 ms |
| Film tab: scrolling 14 rows down the poster grid (incl. loading page 2) | 9 % | 31 ms |

Fast D-pad (phase 7, keys sent in one burst like a held button, 8 rows down and up):

| Change | Janky frames | Median frame |
|---|---|---|
| Before | 55 % | 77 ms |
| Hover-to-focus as a `Modifier.Node` (no coroutines per card), placeholder title only without artwork | 38–49 % | 53–61 ms |

Holding Down still drops frames: every new row has to be composed when it scrolls in, which is
the Chromecast's CPU limit. Scrolling sideways and normal-speed navigation stay around 20 %.
Artwork for the next two rows and the neighbouring cards' hero images is prefetched
(`ImagePrefetcher`), so posters are already there when focus arrives.

Lessons: always test release builds on the TV; avoid full-screen overdraw (stacked full-screen
gradients over artwork) and offscreen masks over scrolling lists.

## Playback hand-off (phase 3)

Verified on a Chromecast with Google TV, Android TV 14, Plex app 2026.24.1 (`tv.plex.app`):

| Strategy | Opens Plex | Starts playback | Right title | Right position |
|---|---|---|---|---|
| `plex://watch/video?uri=server://{machineId}/com.plexapp.plugins.library/library/metadata/{ratingKey}&offset={seconds}` | ✅ | ✅ | ✅ | ✅ |
| `plex://server://…` + `android.intent.extra.START_PLAYBACK` (original brief) | ✅ | ❌ shows Plex home | ❌ | ❌ |
| `https://watch.plex.tv/{movie|show}/{slug}` (slug via metadata.provider.plex.tv `publicPagesURL`) | ✅ | ❌ catalog page | ✅ | – |

The deep-link form was found in the Plex app's own link handling (its JS bundle) and is undocumented,
so it may change with Plex updates. Use **Indstillinger → Hand-off test** to re-check after an update.
Default chain: deep link → watch-link → internal player (phase 4). The legacy intent is only used when
chosen explicitly, because it "succeeds" while Plex ignores it.

## Internal player (phase 4, default)

Media3 ExoPlayer inside Plex Home, so playback never leaves the app:

- **Direct play** of the original file (`{server}{Part.key}`, HTTP range requests). The library is
  MP4/H.264/AAC with embedded `mov_text` subtitles, which the Chromecast plays natively.
- **HLS transcode fallback** (`/video/:/transcode/universal/start.m3u8`, `directStream=1`) if direct
  play fails; the session is stopped again when leaving.
- **Sync**: `/:/timeline` every 10 s and on pause/stop, `/:/scrobble` once past 90 %.
- **Remote**: OK = play/pause (skips the intro while the intro marker is active), ◀ ▶ = ±10 s
  (hold to speed up to 30 s / 60 s steps), ▲ = audio, subtitles and "Åbn i Plex-appen", Back = exit.
- **Next episode**: offered at the final credits marker (or 15 s before the end) with a 10 s
  countdown; it starts automatically unless cancelled.
- All verified on the Chromecast; test plays were reset on the server afterwards.

## Recommendations – "Til dig" (phase 5a)

Rule-based, from the user's own history, no external services (`recommend/`):

- **History**: per library `viewCount>>=1` (movies) / `viewedLeafCount>>=1` (shows), sorted by
  `lastViewedAt`, plus continue-watching items. These filters are per user on a shared server.
  `/status/sessions/history` is deliberately not used: it can expose other users' history.
- **Taste profile**: genres (Danish/English tags normalised), directors, top-3 actors, decade.
  Each watched title is weighted by recency (half-life 60 days) × completion.
- **Candidates**: per library the 80 best-rated and 40 newest unwatched titles.
- **Score**: 0.45 genre + 0.15 director + 0.15 actor + 0.10 decade + 0.15 audience rating.
  Max 3 in a row with the same main genre. Each card says why ("Fordi du så …"); a title used as
  a reason counts less next time, so the reasons vary.
- Cached in memory for 6 hours; on the Chromecast: ~80 watched titles, ~940 candidates, ~2.5 s.
- 5b (Claude API) is not implemented; the `Recommender` interface is ready for it.

## "Til dig" v2 – popular in Denmark and on the server

- **Netflix Top 10 Denmark**: Netflix's official weekly TSV (all countries, ~33 MB), streamed line
  by line and filtered to DK's newest week; cached on disk for 3 days.
- **Library matching** (cached on disk: hits 30 days, misses 7 days): with a TMDB id via
  metadata.provider.plex.tv → `plex://` guid → `{server}/library/all?guid=`; without (Netflix) via
  `{server}/hubs/search` with an exact, normalised title match. The server cannot filter by
  `tmdb://` guids (verified).
- **Ranking**: 55 % popularity (rank, list type, several services) + 45 % the taste profile from
  phase 5a; reason e.g. "Nr. 3 på Netflix · minder om Slow Horses". Topped up with the taste-only
  recommendations. First run ~36 s on the Chromecast (download + matching), then ~4 s from cache.
- **TMDB** (free key in `local.properties` as `TMDB_API_KEY`, compiled into BuildConfig; the
  file is git-ignored): "popular now" per Danish service via `discover` with
  `watch_region=DK&with_watch_providers=…&with_watch_monetization_types=flatrate`. Provider ids
  (verified): Netflix 8, Prime Video 119, HBO Max 1899, Viaplay 76, TV 2 383, DRTV 620. Plain
  popularity returns evergreen catalogue titles, so movies are limited to the last 18 months and
  shows to premieres in the last 2 years (no kids/news/soap). Lists cached 24 h; Netflix Top 10
  titles get TMDB ids via `search/multi` for precise matching. TMDB requests use a separate HTTP
  client so Plex headers/tokens never reach TMDB.
- On the Chromecast: 153 popular titles from 13 lists, 110 found on the server, 8.4 s first run.

## Recommendations v3 – service shelves, "Fordi du så", spotlight

Hjem now has, after "Fortsæt med at se":

1. **Udvalgt til dig** – wide spotlight cards (artwork, title logo, service tag or Top 10 rank,
   "NN % match", reason). The match is relative to the row: the best fit for your taste is 98 %.
2. The two Netflix Top 10 rows.
3. **Fordi du så X** – Plex's own similar titles (`library/metadata/{id}/related`, only the
   `*.similar` hubs) for your most important recent show and movie, re-ranked by taste, with
   captions such as "Også med Zach Woods" or "Også komedie".
4. **[SERVICE] Det bedste – klar hos dig** – one shelf per streaming service (Netflix, Prime Video,
   HBO Max, Viaplay, TV 2 Play, DRTV) with what is popular there now *and* the service's best rated
   titles of all time (TMDB `sort_by=vote_average.desc`, ≥ 1000 votes for films / 300 for shows,
   verified with curl), limited to unwatched titles that the server has. Ordered by popularity
   (65 %) and taste (35 %); shelves with fewer than 5 titles are hidden.

A dry run against the server (Dec 2026) found 25–48 unwatched titles per service, so every shelf
is full. The best-rated lists are cached for a week, the popular-now lists for a day, matches
for 30 days (misses 7 days).

## Scores (IMDb / TMDB / Rotten Tomatoes)

Recommendation posters, Top 10 cards and spotlight cards carry a small **IMDb 8,9** chip; the
hero and the detail page also show it, plus Rotten Tomatoes critics (**RT 96 %**) when known.

Verified with curl on the server: list endpoints (sections, search, guid lookup, continue
watching) only have `audienceRating` with its source in `audienceRatingImage` – IMDb for the
movie libraries, TMDB for the show libraries – and no `include…` parameter adds more. Full
metadata (`/library/metadata/{id}`) and the `*.similar` related hub have the whole `Rating` list
(IMDb, Rotten Tomatoes, TMDB). So the library matcher reads the full item once after a guid match
(cached afterwards; cached hits were already re-read in full), which gives IMDb for shows in the
service shelves and "Til dig"; "Fordi du så" gets it from the related hub. Elsewhere a show may
show its TMDB score, labelled TMDB.

**Minimum score** (*Indstillinger → Til dig på Hjem → Mindste score*, default *Over 7,0*):
"Udvalgt til dig", the Top 10 rows, "Fordi du så" and the service shelves only show titles whose
IMDb score (TMDB when the server has no IMDb score for it) is at least the minimum. Unrated
titles are dropped as well, which removes most TV programmes (talk, reality, news). Choices:
Alle, 6,0, 6,5, 7,0, 7,5, 8,0. The filter is applied before rows are cut to length, so rows stay
full where possible; results are cached per minimum.

## Long press on "Fortsæt med at se"

Holding OK on a card in "Fortsæt med at se" opens a menu: *Fortsæt afspilning*, *Fjern fra
Fortsæt med at se*, *Markér som set*, *Gå til serien / Mere info*, *Annuller*.

- **Fjern** calls `PUT /actions/removeFromContinueWatching?ratingKey=…` (the path the Plex app
  itself uses, found in its bundle; PUT as in Plex Web). Confirmed in use on 20 Dec 2026: titles
  removed from the TV disappeared from the server's `hubs/continueWatching` (8 → 4). The card
  disappears at once and comes back with a message if the server refuses; Plex keeps the progress.
  Holding OK opens the menu; the still-held OK is ignored (`HeldSelectGuard`) so letting go does
  not pick the first item.
- **Markér som set** uses the verified `:/scrobble`; for an episode the next one then appears.
- Google TV's own "Continue watching" row is updated as well.

## TV-guide (Danish TV, "Se live")

A menu item **TV-guide** shows the household's channels – DR1, DR2, DR Ramasjang, TV3+, TV3 Sport,
TV3 Max and See (`LiveTargets`): what is on now with a progress bar and what comes next.
"Hele dagen" opens the channel's timeline for today and the next six days; OK on a programme
shows its description and picture.

- **Data**: TV 2's TVTid (`https://tvtid-api.api.tv2.dk/api/tvtid/v1/`, the API behind
  tvtid.tv2.dk, no login): `schedules/channels`, `epg/dayviews/{date}?ch=…` (one request for all
  channels, cached 30 min) and `schedules/channels/{id}/programs/{id}`. Verified with curl,
  fixtures `tvtid_*.json`. The Plex server has no tuner (`/media/providers` lists only the library),
  so live pictures cannot come from Plex.
- **Se live** opens the channel in its own app (links checked on the TV with
  `adb shell cmd package resolve-activity --brief -a android.intent.action.VIEW -d <url> <pkg>`):
  DR channels via DRTV `https://www.dr.dk/drtv/kanal/{slug}`, which starts the channel directly
  (tried on the TV). TV3+, TV3 Sport, TV3 Max and See via Norlys Play (`com.teracom.dk.boxerplay`),
  which only has `norlysplay://tvguide` / `frontpage`, so its own TV guide opens and the channel
  is picked there. If a link does not resolve, the app is started instead.
- The guide keeps working when the Plex server is offline.

## Google TV "Continue watching" (phase 6, experimental)

- In-progress titles (>1 min, <90 %) are published with the legacy Watch Next API
  (`androidx.tvprovider`, `WATCH_NEXT_TYPE_CONTINUE`): mirrored from Plex's continue watching on
  app start, updated when the internal player stops, removed when watched. Cards open
  `plexhome://play/{ratingKey}`, which runs the normal playback chain (verified with `am start`).
- Posters for the launcher need the server token in the URL (the launcher cannot send headers).
- **Result on the Chromecast with Google TV (Android TV 14):** the programs are written
  ("Watch Next: 5 published"), but the Google TV launcher does not show them in "Se videre".
  Its log says `SetWatchNextVerificatio: Watch next verification data is empty` – Google TV only
  shows Watch Next content from verified apps, which a sideloaded app is not. Google also
  announced the legacy API loses support in 2H 2027; its successor (Engage SDK) requires
  allow-listing by Google. The code stays in place and is harmless; the rest of the app is
  unaffected.

## Film and Serier – search, filters, sorting

The two tabs are browse pages: a filter bar on top and a 7-column poster grid that loads 60 titles
at a time as you scroll (`BrowseRepository`, `BrowseViewModel`, `BrowseScreen`).

| Control | Plex parameter (verified with curl) |
|---|---|
| Search ("Søg i film") | `title=<substring>` (debounced 400 ms) |
| Bibliotek | `library/sections/{id}/all`; "Alle biblioteker" uses `library/all?type=1\|2` |
| Genre | `genre=<key>[,<key>…]` – comma = OR; Danish/English duplicates ("Adventure"/"Eventyr") are merged |
| Årti | `decade=1990` |
| Sortér | `sort=addedAt:desc`, `year:desc`, `titleSort`, `audienceRating:desc` |
| Kun usete | `unwatched=1` |

The default library is the biggest one: `library/all` without filters takes ~5 s on this server,
a single section or any filter is well under a second.

On Google TV the keyboard opens as soon as a text field gets focus, so the search pill is a plain
button while you move around with the D-pad; OK turns it into a text field.

**Back** works like in the streaming apps: it first undoes the page's own state (search text,
filters, an open choice panel), then moves focus to the side menu, then goes to "Hjem"; only Back
on the "Hjem" menu item leaves the app.

## Settings, robustness and accessibility (phase 7)

**Indstillinger**: server (name, connection, "Find forbindelse igen"), preferred playback with its
fallback order, "Til dig på Hjem" (popular + taste / taste only / off), "Ryd cache" with the size
used, hand-off test and connection debug, two-step logout, app version and build.

**ServerHealth** (`data/ServerHealth.kt`) watches all traffic to the server:

- A network failure triggers a probe of the current address. If it is dead, plex.tv is asked for
  the server's connections again and Homex switches to one that answers (the friend's IP can change).
  If none answers, the tabs show "Kan ikke få forbindelse til …" and Homex retries every 30 s.
- A 401 checks the account token with plex.tv: expired → back to login with an explanation; still
  valid → the server's own token is refreshed; a second 401 right after → login.
- Tokens are only sent where they belong: the account token to `*.plex.tv`, the server token to the
  server's own address (scheme, host and port), nothing to anyone else (e.g. netflix.com).

**Readability at 3 m**: descriptions 18 sp, secondary text 16 sp, nothing below 12 sp; secondary
grey raised to 6:1 contrast; white focus outline/fill on everything focusable. The side menu has
fixed Up/Down order, and Right from the menu returns to the last focused element on the page.
