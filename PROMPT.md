# Plex Home – egen Google TV-app oven på Plex
 
> **Til Simon (læs først – det her er ikke en del af prompten til Claude Code)**
>
> 1. Opret en tom mappe, fx `plex-home/`, og læg denne fil i den som `PROMPT.md`.
> 2. Klar inden start (tager ca. 20 min, se *Bilag A* nederst):
>    - Android Studio installeret (giver Android SDK, `adb` og JDK 17)
>    - Developer mode slået til på dit Google TV
>    - IP-adressen på din Plex-server
>    - Plex-appen installeret på TV'et
> 3. Start Claude Code i mappen og skriv:
>    `Læs PROMPT.md grundigt og start med Fase 0. Stil spørgsmålene i "Før du går i gang" først.`
> 4. Kør én fase ad gangen. Når Claude Code skriver en **🧑 DIN TUR**-boks, gør du præcis det, der står, og sender resultatet tilbage.
> 5. Hvis noget går i stå, så kig i *Bilag B: Når Claude Code ikke kan komme videre*.
 
---
 
## Rolle og mål
 
Du er en erfaren Android TV-udvikler (Kotlin, Jetpack Compose for TV, Media3). Du skal bygge **"Plex Home"**: en sideloadet Google TV-app, der er min egen forside oven på min Plex Media Server.
 
Appen skal:
 
1. Vise mit Plex-bibliotek i en TV-venlig UI: *Fortsæt med at se*, *Til dig* (anbefalinger), *Nyligt tilføjet* og en række pr. bibliotek.
2. Lave anbefalinger ud fra min egen seerhistorik.
3. **Overlade afspilningen til den officielle Plex-app**, når jeg vælger en titel. Det skal gå gennem en kæde af fallbacks, og til sidst skal appens egen afspiller (Media3) kunne tage over.
4. Holde min seerstatus synkron med Plex (det, jeg ser, skal stå i *Fortsæt med at se* overalt).
5. Lægge mine titler i *Fortsæt med at se* på Google TV's startskærm, hvis platformen tillader det (eksperimentelt).
 
Det er et personligt projekt. Appen skal ikke i Play Store, men koden skal være ren, testet og let at bygge videre på.
 
## Før du går i gang: spørg mig om
 
1. Hvilken TV-enhed jeg har (Chromecast with Google TV, Google TV Streamer eller et TV med indbygget Google TV) og hvilken Android-version, den kører.
2. Hvilket styresystem min computer kører (macOS/Windows/Linux).
3. Om Plex-serveren står på samme lokalnetværk som TV'et, og hvad dens IP er.
4. Om jeg vil bruge Claude API til anbefalinger (Fase 5b). Det kræver en betalt API-nøgle, som er adskilt fra mit Claude-abonnement.
 
Stil spørgsmålene samlet, vent på svar, og start så Fase 0.
 
---
 
## Arbejdsregler (gælder hele projektet)
 
**Sprog:** Skriv til mig på dansk. Kode, kommentarer, commit-beskeder og identifiers skal være på engelsk.
 
**Faser:** Arbejd én fase ad gangen. Når en fase er færdig, så **stop** og aflever en statusrapport i dette format:
 
```
## ✅ Fase X færdig
Hvad er bygget: (3-6 punkter)
Sådan tester du: (nummererede trin)
Kendte begrænsninger: (ærligt)
 
## 🧑 DIN TUR
1. Præcis handling (med kommando eller menusti)
2. ...
Forventet resultat: ...
Send mig: (præcis hvad jeg skal kopiere tilbage, fx output fra en kommando eller et foto af skærmen)
 
## Næste fase
Fase Y: én linje om hvad den indeholder
```
 
**DIN TUR-reglen:** Hver gang noget kræver mig (fysisk adgang til TV'et, et login i en browser, et klik i Android Studios GUI, en hemmelig nøgle eller et valg, kun jeg kan træffe), skal du:
 
- skrive en **🧑 DIN TUR**-boks med nummererede trin og nøjagtige menustier/kommandoer. Skriv ikke bare "aktivér developer mode"; skriv hele stien.
- skrive, hvad jeg skal se, når det er lykkedes, og hvad jeg skal gøre, hvis jeg ser noget andet.
- skrive præcis, hvad jeg skal sende tilbage.
- lade være med at gætte dig forbi det. Vent på mit svar.
 
**Verifikation før påstand:**
 
- Plex' API er dårligt dokumenteret. **Gæt ikke på endpoints eller felter.** Test et endpoint med `curl` mod min server (med `Accept: application/json`), før du skriver kode mod det, og gem svaret som test-fixture i `app/src/test/resources/fixtures/`. Hvis du ikke selv kan nå serveren, så giv mig `curl`-kommandoen i en DIN TUR-boks, og bed mig sende outputtet.
- Hver fase skal ende med en grøn `./gradlew assembleDebug` og `./gradlew testDebugUnitTest`. Kør dem selv. Påstå aldrig, at noget virker, hvis du ikke har kørt det.
- Hvis du er i tvivl om en biblioteksversion eller et API, så tjek den aktuelle dokumentation i stedet for at stole på hukommelsen.
 
**Hemmeligheder:** Plex-token og API-nøgler må aldrig ende i git. Brug `local.properties` → `BuildConfig` til nøgler i build-tid og DataStore til tokens i runtime. Opret `.gitignore` i Fase 0.
 
**Git:** Initialisér et repo i Fase 0 og commit efter hver fase med en beskrivende besked.
 
**Logging:** Brug ét fælles log-tag, `PlexHome`, så jeg kan filtrere med `adb logcat -s PlexHome`.
 
---
 
## Tech stack
 
| Område | Valg |
|---|---|
| Sprog | Kotlin (seneste stabile) |
| UI | Jetpack Compose + `androidx.tv:tv-material` (seneste stabile) |
| Netværk | OkHttp + Retrofit + kotlinx.serialization (`ignoreUnknownKeys = true`) |
| Billeder | Coil (Compose) |
| Lagring | DataStore (settings, token), Room kun hvis det giver mening til cache |
| Afspiller | Media3 ExoPlayer + `media3-exoplayer-hls` + `media3-ui` |
| Asynkront | Coroutines + Flow |
| DI | Simpel manuel DI (en `AppContainer`). Ingen Hilt, medmindre du begrunder det |
| minSdk / targetSdk | minSdk 26, targetSdk seneste stabile |
| Test | JUnit + fixtures (optaget JSON fra min server) + MockWebServer |
 
**Manifest-krav til TV:** `android.software.leanback` som `required="false"`, `android.hardware.touchscreen` som `required="false"`, en `LEANBACK_LAUNCHER`-intent-filter og et banner på 320×180 dp. Lav et simpelt, originalt banner (tekst "Plex Home" på mørk baggrund), og brug ikke Plex' logo.
 
**Pakkestruktur:**
 
```
app/src/main/java/dk/simon/plexhome/
  data/plextv/        # plex.tv: PIN-login, resources (servere)
  data/pms/           # Plex Media Server: hubs, library, metadata, timeline
  data/model/         # DTO'er (serialization)
  domain/             # MediaItem, Show, Episode, Library – rene app-modeller
  recommend/          # Recommender-interface + implementationer
  playback/           # PlaybackLauncher-kæden + intern afspiller
  integration/        # Google TV Watch Next
  ui/home, ui/detail, ui/player, ui/settings, ui/debug, ui/login
  AppContainer.kt
```
 
**Fælles Plex-headers** (et OkHttp-interceptor sætter dem på alle kald):
`Accept: application/json`, `X-Plex-Product: Plex Home`, `X-Plex-Version: <versionName>`, `X-Plex-Client-Identifier: <UUID genereret én gang og gemt i DataStore>`, `X-Plex-Platform: Android`, `X-Plex-Device: <Build.MODEL>`, `X-Plex-Token: <token>` (når den findes).
 
---
 
## Fase 0: Miljø og "Hello TV"
 
**Mål:** Et tomt Compose for TV-projekt, der bygger og kan installeres på mit TV.
 
1. Tjek miljøet: `java -version` (17+), `ANDROID_HOME`/`ANDROID_SDK_ROOT`, `adb version`, og at SDK-platformen og build-tools er installeret. Hvis noget mangler, så lav en DIN TUR-boks (se Bilag A for de præcise trin).
2. Scaffold projektet med Gradle wrapper, version catalog (`libs.versions.toml`), `.gitignore`, `README.md` og git init.
3. Lav én skærm, der viser "Plex Home 👋" med en fokuserbar knap (for at teste fokus og D-pad).
4. Byg debug-APK'en.
5. DIN TUR: Slå developer mode til på TV'et, forbind med `adb`, og installér (se Bilag A, trin 3–5). Til sidst skal jeg se appen i TV'ets app-liste og kunne åbne den.
 
**Accept:** Appen kan åbnes fra Google TV's app-liste, og knappen kan fokuseres med fjernbetjeningen.
 
## Fase 1: Login og serverforbindelse
 
**Mål:** Log ind på Plex fra TV'et uden at skrive kodeord med fjernbetjeningen.
 
1. **PIN-login (link-kode):** `POST https://plex.tv/api/v2/pins` *uden* `strong=true`. Svaret indeholder `id` og en kort `code`. Vis koden stort på TV'et med teksten "Gå til plex.tv/link på din telefon og indtast koden". Poll `GET https://plex.tv/api/v2/pins/{id}` hvert 2. sekund, indtil `authToken` ikke er null, eller PIN'en udløber. Hvis den udløber, så lav automatisk en ny.
2. Valider token med `GET https://plex.tv/api/v2/user`.
3. **Find server:** `GET https://plex.tv/api/v2/resources?includeHttps=1&includeRelay=1`. Filtrér på `provides` indeholdende `server`. Brug serverens egen `accessToken`, hvis den findes. Vælg forbindelse i denne rækkefølge: lokal (`local=true`) → remote → relay. Test hver forbindelse med `GET {uri}/identity` (timeout 3 s), og brug den første, der svarer. Gem `machineIdentifier`, valgt URI og token i DataStore.
4. **Fallback til manuel opsætning:** Lav en settings-skærm, hvor jeg kan indtaste server-URL og token manuelt (se Bilag B, "Find dit Plex-token").
5. Lav en debug-skærm, der viser servernavn, `machineIdentifier`, valgt forbindelse og svartid.
 
**Accept:** Jeg logger ind via plex.tv/link på telefonen, og TV'et viser mit servernavn. Når appen genstartes, er jeg stadig logget ind.
 
## Fase 2: Forside og detaljeside
 
**Mål:** En hurtig, flot TV-forside med rigtige data.
 
1. **Find de rigtige endpoints med curl først** og gem fixtures. Kandidater (verificér dem på min server):
   - Fortsæt med at se: `/hubs/continueWatching` (fallback: `/library/onDeck`)
   - Nyligt tilføjet: `/library/recentlyAdded` eller `/hubs/promoted`
   - Biblioteker: `/library/sections` og derefter `/library/sections/{id}/all`
   - Metadata: `/library/metadata/{ratingKey}` (inkl. `Guid`-arrayet med imdb/tmdb, `viewOffset`, `viewCount`, `lastViewedAt`)
   - Serie → sæsoner → afsnit: `/library/metadata/{ratingKey}/children`
2. **Billeder:** Brug Plex' transcoder til posters i den rigtige størrelse: `{server}/photo/:/transcode?width=W&height=H&minSize=1&upscale=1&url={urlencoded thumb}&X-Plex-Token=...`. Hent ikke billeder i fuld størrelse.
3. **Forside:** Hero-område øverst med backdrop og titel på det fokuserede element. Under det kommer rækkerne *Fortsæt med at se* (med progress-bar), *Til dig* (placeholder til Fase 5), *Nyligt tilføjet* og én række pr. bibliotek. Lazy-loading, skeletons mens der loades, og en tydelig fejlbesked med "Prøv igen", hvis serveren ikke svarer.
4. **Detaljeside:** Backdrop, titel, år, varighed, genrer, resumé og knapperne **▶ Afspil** og **Afspil fra start** (hvis `viewOffset` > 0). For serier: sæsonvælger og afsnitsliste, hvor næste usete afsnit er fremhævet.
5. Fokus skal føles godt: tydelig scale/glow på fokuseret kort og hover-states, så appen også virker med pointer-fjernbetjening/mus.
 
**Accept:** Forsiden loader på under ca. 2 sekunder på lokalnetværk, D-pad-navigationen føles naturlig, og data matcher det, jeg ser i Plex.
 
## Fase 3: Overlevering til Plex-appen (kerneoplevelsen)
 
**Mål:** Når jeg trykker ▶, åbner den officielle Plex-app og afspiller titlen.
 
Byg et `PlaybackLauncher`-interface og en kæde af strategier. Rækkefølgen skal kunne ændres i settings.
 
1. **`PlexIntentLauncher` (primær):**
   - `Intent(Intent.ACTION_VIEW, Uri.parse("plex://server://{machineIdentifier}/com.plexapp.plugins.library/library/metadata/{ratingKey}"))`
   - extra `android.intent.extra.START_PLAYBACK = true` (`false` åbner kun infosiden, hvilket skal kunne vælges)
   - `setPackage("com.plexapp.android")`, `FLAG_ACTIVITY_NEW_TASK`
   - Film og afsnit: brug deres egen `ratingKey`. Serie: slå næste afsnit op (onDeck for serien eller første usete) og send afsnittets `ratingKey`.
   - Fejl: `ActivityNotFoundException` → næste strategi.
2. **`WatchPlexLinkLauncher` (fallback):**
   - Find titlens IMDb/TMDB-guid fra metadata.
   - Slå slug op: `GET https://metadata.provider.plex.tv/library/metadata/matches?guid=imdb://tt...&type=1` (type 1 = film, 2 = serie), med `X-Plex-Token`. Verificér svarformatet med curl først.
   - Åbn `https://watch.plex.tv/{movie|show}/{slug}` med `ACTION_VIEW` og `setPackage("com.plexapp.android")`. Cache slug-opslag.
   - Bemærk: Den her åbner sandsynligvis titelsiden i Plex, ikke afspilningen direkte.
3. **`InternalPlayerLauncher` (sidste udvej):** Åbner appens egen afspiller (Fase 4).
 
**Problem:** Et intent kan "lykkes" uden at Plex gør noget (Plex har tidligere ændret sin intent-håndtering). Derfor:
 
- Lav en **Hand-off test**-skærm under debug: vælg en titel, kør hver strategi for sig, og log præcis hvilket intent der blev sendt.
- Lav en setting: "Foretrukken afspilning: Plex-app (intent) / Plex-app (watch-link) / Indbygget afspiller".
 
**DIN TUR (forventet):** Test hver strategi på TV'et med en film og et afsnit, og send mig et skema: strategi × (åbnede Plex? / startede afspilning? / rigtig titel? / rigtig position?). Send også `adb logcat -s PlexHome` fra testen. Ud fra det vælger vi standardrækkefølgen.
 
**Accept:** Mindst én strategi starter den rigtige titel i Plex fra rigtig position, og standardrækkefølgen er sat ud fra testen.
 
## Fase 4: Indbygget afspiller (robust fallback)
 
**Mål:** Afspilning direkte i Plex Home, med fuld synk af seerstatus til Plex.
 
1. **Direct play:** Find `Media[0].Part[0].key` i metadata, og afspil `{server}{partKey}?X-Plex-Token=...` med ExoPlayer.
2. **Fallback til transcode (HLS)**, hvis direct play fejler (codec, container eller lyd): byg en URL til `{server}/video/:/transcode/universal/start.m3u8` med `path=/library/metadata/{ratingKey}`, `protocol=hls`, `directPlay=0`, `directStream=1`, `mediaIndex=0`, `partIndex=0`, `offset={sekunder}` samt client identifier og token. Verificér de nødvendige parametre mod min server.
3. **Genoptag** fra `viewOffset`.
4. **Synk til Plex:**
   - `/:/timeline?ratingKey=…&key=/library/metadata/…&state=playing|paused|stopped&time={ms}&duration={ms}` hvert 10. sekund og ved pause/stop.
   - Markér som set ved > 90 %: `/:/scrobble?key={ratingKey}&identifier=com.plexapp.plugins.library`.
5. **Fjernbetjening:** Play/pause, ±10 s på venstre/højre, og hold for hurtig spoling. Undertekst- og lydsporvælger ud fra `Stream`-listen. Brug Plex' sidecar-undertekster, hvis der er nogen.
6. **Næste afsnit:** Spørg "Næste afsnit om 10 sek." ved slutningen af et afsnit.
 
**Accept:** En film kan ses fra start til slut, og bagefter står den som set i Plex på min telefon. Hvis jeg stopper halvvejs, står den i *Fortsæt med at se* i den officielle Plex-app med rigtig position.
 
## Fase 5: Anbefalinger, "Til dig"
 
**5a – Regelbaseret (altid aktiv, ingen omkostninger):**
 
- Byg en smagsprofil ud fra de sete titler: genrer, instruktører, top-3 skuespillere, årti, `audienceRating`/`rating`. Vægt titlerne efter hvor nyligt de er set (`lastViewedAt`, halveringstid ca. 60 dage) og om de er set færdig.
- Score alle usete titler i biblioteket, og hold mangfoldighed (maks. 3 i træk fra samme genre).
- Hver anbefaling får en kort begrundelse, fx "Fordi du så *Severance*", som vises på kortet.
- `Recommender`-interfacet skal være rent og testbart. Skriv unit tests med fixtures.
 
**5b – Claude API (valgfri, kun hvis jeg har sagt ja):**
 
- `ClaudeRecommender` kalder Anthropic Messages API (`https://api.anthropic.com/v1/messages`, header `x-api-key` og `anthropic-version`) med model `claude-haiku-5-5`. Tjek docs.claude.com for den aktuelle model og version-header.
- Input: kompakt JSON med mine sidste ca. 50 sete titler (titel, år, genrer, om de er set færdig) og op til 200 usete kandidater (ratingKey, titel, år, genrer, kort resumé).
- Bed om struktureret JSON-output: `[{ratingKey, reason_da}]`, maks. 20. Validér, at alle ratingKeys findes i kandidatlisten, og smid resten væk.
- Cache resultatet i 24 timer. Ved fejl eller manglende nøgle falder den stille tilbage til 5a.
- Nøglen ligger i `local.properties` som `ANTHROPIC_API_KEY` → `BuildConfig`. Den må aldrig committes.
 
**Accept:** *Til dig*-rækken viser relevante, usete titler med begrundelse, og testene er grønne.
 
## Fase 6: Google TV-startskærm (eksperimentel)
 
**Mål:** Mine titler vises i Google TV's egen *Fortsæt med at se*-række.
 
**Vær ærlig over for mig om begrænsningerne:**
 
- Det legacy **Watch Next API** (`androidx.tvprovider`, `WatchNextProgram`) virker stadig, men Google har meldt, at det mister support i 2. halvdel af 2027.
- Afløseren, **Engage SDK**, kræver allowlisting hos Google, så det er næppe realistisk for en sideloadet hobby-app.
 
Implementér derfor Watch Next:
 
- Publicér/opdatér `WatchNextProgram` (type `WATCH_NEXT_TYPE_CONTINUE`, `lastPlaybackPositionMillis`, `durationMillis`, poster, `intentUri`), når jeg stopper midt i noget (fra intern afspiller), og ved app-start ud fra Plex' continueWatching.
- `intentUri` skal pege på et deep link i Plex Home (fx `plexhome://play/{ratingKey}`), som derefter kører `PlaybackLauncher`-kæden.
- Fjern programmer, der er set færdig.
 
**DIN TUR:** Tjek om rækken dukker op på startskærmen. Hvis ikke, så tjek om "Plex Home" kan slås til under TV'ets indstillinger for startskærm/apps. Send mig et foto.
 
**Accept:** Enten virker det, eller også har vi dokumenteret i README, at Google TV ikke viser det for sideloadede apps på min enhed. Begge dele er ok.
 
## Fase 7: Finpudsning
 
- Settings-skærm: server, log ud, afspilningsstrategi, anbefalingskilde, ryd cache, appversion.
- Robusthed: serveren er offline, token er udløbet (automatisk tilbage til login), timeouts, tomme biblioteker.
- Ydelse: billedcache, prefetch af næste række, ingen jank ved hurtig D-pad-scroll.
- Tilgængelighed: tydelig fokus, læsbar tekst på 3 meters afstand (min. ca. 18sp brødtekst).
- README: build, installation, opdatering og fejlfinding.
 
---
 
## Bilag A: Det du skal gøre manuelt (opsætning)
 
**1. Installér Android Studio**
Hent fra developer.android.com/studio og installér med standardvalg. Åbn det én gang, og lad det hente SDK'et færdigt.
Åbn derefter *Settings → Languages & Frameworks → Android SDK → SDK Tools* og sæt flueben ved **Android SDK Platform-Tools** og **Android SDK Build-Tools**.
 
**2. Gør `adb` tilgængelig i terminalen**
- macOS: tilføj til `~/.zshrc`:
  `export ANDROID_HOME="$HOME/Library/Android/sdk"` og `export PATH="$PATH:$ANDROID_HOME/platform-tools"`. Kør derefter `source ~/.zshrc`.
- Windows: sæt miljøvariablen `ANDROID_HOME` til `%LOCALAPPDATA%\Android\Sdk`, og tilføj `%ANDROID_HOME%\platform-tools` til `Path`. Genstart terminalen.
- Test: `adb version` skal vise et versionsnummer.
 
**3. Developer mode på Google TV**
*Indstillinger → System → Om → Android TV OS-build*: Klik **7 gange** på "Android TV OS-build", indtil der står, at du er udvikler.
Gå derefter til *Indstillinger → System → Udviklerindstillinger* og slå **USB-fejlretning** til.
 
**4. Forbind computeren til TV'et over WiFi**
Find TV'ets IP under *Indstillinger → Netværk og internet → (dit netværk)*.
- **Chromecast with Google TV (ældre):** `adb connect <TV-IP>:5555`. Der kommer en dialog på TV'et: vælg **Tillad altid** og OK.
- **Google TV Streamer / nyere enheder:** Slå **Trådløs fejlretning** til under Udviklerindstillinger, og vælg *Par enhed med parringskode*. Kør `adb pair <IP>:<parringsport>` og indtast koden. Kør derefter `adb connect <IP>:<port>` (porten vises på skærmen "Trådløs fejlretning").
- Tjek: `adb devices` skal vise TV'et som `device` (ikke `unauthorized`).
 
**5. Installér appen**
`adb install -r app/build/outputs/apk/debug/app-debug.apk`
Appen ligger nu under *Apps* på TV'et. Første gang kan du flytte den op blandt favoritterne.
 
**6. (Valgfrit) Anthropic API-nøgle til Fase 5b**
Opret en nøgle på console.anthropic.com. Den faktureres separat fra dit Claude-abonnement, men forbruget her er meget lille.
Læg den i `local.properties` i projektet: `ANTHROPIC_API_KEY=sk-ant-...`
 
---
 
## Bilag B: Når Claude Code ikke kan komme videre
 
| Situation | Hvad du gør |
|---|---|
| **Claude Code kan ikke finde `adb`/SDK** | Gennemgå Bilag A trin 1–2, åbn en ny terminal, og start Claude Code igen. Send output af `adb version` og `echo $ANDROID_HOME`. |
| **`adb devices` viser `unauthorized`** | Kig på TV-skærmen og godkend dialogen. Hvis der ikke er nogen dialog: `adb kill-server`, og forbind igen. |
| **`adb connect` timer ud** | Tjek at TV og computer er på samme netværk, og at IP'en er rigtig. Prøv den trådløse parring (trin 4b). Genstart TV'et som sidste udvej. |
| **Find dit Plex-token manuelt** | Åbn app.plex.tv i en browser på computeren, åbn en film → **⋯ → Hent info → Vis XML**. I URL'en på den side står `X-Plex-Token=...`. Den værdi er dit token. Del den ikke offentligt. |
| **Find serverens machineIdentifier** | Åbn `http://<server-IP>:32400/identity` i browseren. Værdien `machineIdentifier` er den, der skal bruges. |
| **Claude Code beder om curl-output** | Kør kommandoen præcis, som den står, og send hele svaret. Fjern dit token fra outputtet, hvis det står der. |
| **Plex åbner, men afspiller ikke** | Kør Hand-off test-skærmen (Fase 3), og send skemaet plus `adb logcat -s PlexHome` til Claude Code. Skift evt. strategi under settings. |
| **Appen crasher** | Kør `adb logcat -d \| grep -A 30 "FATAL EXCEPTION"` (Windows: `adb logcat -d > log.txt`, og send filen), og send resultatet. |
| **Build fejler i Claude Code, men det virker i Android Studio (eller omvendt)** | Åbn projektmappen i Android Studio, vent på "Gradle sync", og send den første fejl fra *Build*-panelet. |
| **Du vil teste uden TV** | Android Studio → *Device Manager → Create Device → TV → Television (1080p)* med et nyt Google TV-image. Start det, så kan Claude Code installere på det med `adb`. |
| **Watch Next-rækken vises ikke (Fase 6)** | Det er forventeligt på nogle enheder. Accepter det, og gå videre. Resten af appen påvirkes ikke. |
| **Generelt: Claude Code kører i ring** | Skriv: "Stop. Opsummér hvad du har prøvet, hvad fejlen præcist er, og giv mig en DIN TUR-boks med det, jeg kan gøre for at hjælpe." |
