package dk.simon.plexhome

import android.content.Context
import android.os.Build
import dk.simon.plexhome.data.PlexClientInfo
import dk.simon.plexhome.data.PlexHeadersInterceptor
import dk.simon.plexhome.data.PlexTokenProvider
import dk.simon.plexhome.data.sessionTokenFor
import dk.simon.plexhome.tvguide.LiveLauncher
import dk.simon.plexhome.tvguide.TvGuideRepository
import dk.simon.plexhome.tvguide.TvTidApi
import dk.simon.plexhome.data.AccountCheck
import dk.simon.plexhome.data.ServerHealth
import dk.simon.plexhome.data.ServerHealthInterceptor
import dk.simon.plexhome.data.plextv.CandidateConnection
import kotlinx.coroutines.flow.first
import dk.simon.plexhome.data.plextv.PinLogin
import dk.simon.plexhome.data.plextv.PlexAccountRepository
import dk.simon.plexhome.data.plextv.PlexTvApi
import dk.simon.plexhome.data.plextv.ServerConnectionSelector
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.PmsApi
import dk.simon.plexhome.data.pms.PmsApiProvider
import dk.simon.plexhome.data.pms.PmsProbe
import android.net.Uri
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.integration.WatchNextEntry
import dk.simon.plexhome.integration.WatchNextPublisher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import dk.simon.plexhome.data.settings.ForYouMode
import dk.simon.plexhome.data.settings.SettingsStore
import dk.simon.plexhome.recommend.Recommender
import coil3.SingletonImageLoader
import kotlinx.coroutines.withContext
import dk.simon.plexhome.playback.AndroidIntentStarter
import dk.simon.plexhome.playback.InternalPlayerLauncher
import dk.simon.plexhome.playback.MetadataProviderApi
import dk.simon.plexhome.playback.PlaybackService
import dk.simon.plexhome.playback.PlayerRequest
import dk.simon.plexhome.playback.PlexDeepLinkLauncher
import dk.simon.plexhome.playback.PlexLegacyIntentLauncher
import dk.simon.plexhome.playback.WatchLinkResolver
import dk.simon.plexhome.playback.WatchPlexLinkLauncher
import dk.simon.plexhome.recommend.PlexRecommendationSource
import dk.simon.plexhome.recommend.RuleBasedRecommender
import dk.simon.plexhome.recommend.popular.CachedPopularList
import dk.simon.plexhome.recommend.popular.DanishService
import dk.simon.plexhome.recommend.popular.PopularKind
import dk.simon.plexhome.recommend.popular.PopularList
import dk.simon.plexhome.recommend.popular.PopularType
import dk.simon.plexhome.recommend.popular.TmdbApi
import dk.simon.plexhome.recommend.popular.TmdbIdentified
import dk.simon.plexhome.recommend.popular.TmdbServiceList
import dk.simon.plexhome.recommend.popular.FileMatchCache
import dk.simon.plexhome.recommend.popular.LibraryMatcher
import dk.simon.plexhome.recommend.popular.NetflixTop10Source
import dk.simon.plexhome.recommend.popular.PopularityRecommender
import dk.simon.plexhome.data.session.Session
import okio.Path.Companion.toOkioPath
import dk.simon.plexhome.data.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** Manual dependency injection: one instance per process, created in [PlexHomeApp]. */
class AppContainer(context: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val sessionStore = SessionStore(context)
    val settingsStore = SettingsStore(context)

    /** Null until DataStore has been read once; screens wait for the first real value. */
    val session: StateFlow<Session?> = sessionStore.session.stateIn(appScope, SharingStarted.Eagerly, null)

    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val clientInfo: PlexClientInfo by lazy {
        PlexClientInfo(
            // Read once on a background (OkHttp) thread; DataStore is fast after first access.
            clientIdentifier = runBlocking { sessionStore.clientIdentifier() },
            product = "Homex",
            version = BuildConfig.VERSION_NAME,
            platform = "Android",
            device = Build.MODEL ?: "Android TV",
        )
    }

    private val tokenProvider = PlexTokenProvider { url -> sessionTokenFor(url, session.value) }

    /** Headers and tokens only; used for probing addresses (must not feed [serverHealth] itself). */
    private val baseOkHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(PlexHeadersInterceptor({ clientInfo }, tokenProvider))
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    // Image requests are too chatty to log one by one.
                    HttpLoggingInterceptor { if ("/photo/:/transcode" !in it) PlexLog.d(it) }.apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader(PlexHeadersInterceptor.TOKEN_HEADER)
                        redactQueryParams(PlexHeadersInterceptor.TOKEN_HEADER)
                    },
                )
            }
        }
        .build()

    /** The app's client: [baseOkHttp] plus failure reporting to [serverHealth]. */
    val okHttp: OkHttpClient = baseOkHttp.newBuilder()
        .addInterceptor(ServerHealthInterceptor { serverHealth })
        .build()

    val plexTvApi: PlexTvApi = Retrofit.Builder()
        .baseUrl(PlexTvApi.BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(PlexTvApi::class.java)

    private val metadataProviderApi: MetadataProviderApi = Retrofit.Builder()
        .baseUrl(MetadataProviderApi.BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(MetadataProviderApi::class.java)

    val accountRepository = PlexAccountRepository(plexTvApi)
    val pmsProbe = PmsProbe(baseOkHttp, json)
    val connectionSelector = ServerConnectionSelector(pmsProbe)
    private val pmsApiProvider = PmsApiProvider(okHttp, json)

    fun newPinLogin() = PinLogin(plexTvApi)


    /** Shown on the login screen after an automatic logout (expired token, revoked share). */
    val loginMessage = MutableStateFlow<String?>(null)

    val serverHealth: ServerHealth by lazy {
        ServerHealth(
            scope = appScope,
            session = { session.value },
            probe = { server ->
                val id = pmsProbe.probe(CandidateConnection(server.uri, server.connectionKind), server.accessToken).machineIdentifier
                id != null && (server.machineIdentifier.isBlank() || id == server.machineIdentifier)
            },
            checkAccount = { token ->
                try {
                    accountRepository.validateToken(token)
                    AccountCheck.VALID
                } catch (e: retrofit2.HttpException) {
                    if (e.code() == 401) AccountCheck.EXPIRED else AccountCheck.UNKNOWN
                } catch (e: java.io.IOException) {
                    AccountCheck.UNKNOWN
                }
            },
            servers = accountRepository::servers,
            select = connectionSelector::select,
            saveServer = { server ->
                sessionStore.saveServer(server)
                session.first { it?.server == server } // screens reload with the new address
            },
            logout = { message ->
                PlexLog.w("Automatic logout: $message")
                loginMessage.value = message
                resetRecommendations()
                sessionStore.clear()
            },
        )
    }

    private val intentStarter = AndroidIntentStarter(context.applicationContext)
    private val watchLinkResolver = WatchLinkResolver(metadataProviderApi)

    val playbackService = PlaybackService(
        launchers = listOf(
            PlexDeepLinkLauncher(intentStarter),
            WatchPlexLinkLauncher(intentStarter, watchLinkResolver) { showKey ->
                libraryRepository().item(showKey)?.guids.orEmpty()
            },
            InternalPlayerLauncher { request -> playerRequests.tryEmit(request) },
            PlexLegacyIntentLauncher(intentStarter),
        ).associateBy { it.strategy },
        repository = ::libraryRepository,
        server = ::requireServer,
    )

    /** Repository for the currently selected server. Only call while logged in. */
    fun libraryRepository(): LibraryRepository = LibraryRepository(pmsApi())

    fun pmsApi(): PmsApi = pmsApiProvider.forServer(requireServer())

    fun serverUri(): String = requireServer().uri

    /** Null when no TMDB_API_KEY is set in local.properties; then only Netflix Top 10 is used. */
    private val tmdbApi: TmdbApi? = BuildConfig.TMDB_API_KEY.takeIf { it.isNotBlank() }?.let { key ->
        Retrofit.Builder()
            .baseUrl(TmdbApi.BASE_URL)
            .client(
                // Separate client: Plex headers/tokens must not go to TMDB.
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val url = chain.request().url.newBuilder().addQueryParameter("api_key", key).build()
                        chain.proceed(chain.request().newBuilder().url(url).build())
                    }
                    .build(),
            )
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TmdbApi::class.java)
    }

    private val matchCacheFile = context.filesDir.resolve("library_matches.json")
    private val matchCache = FileMatchCache(matchCacheFile, json)
    private val recommendationSource = PlexRecommendationSource(::libraryRepository)
    private val tasteRecommender = RuleBasedRecommender(recommendationSource)
    private val cacheDir = context.cacheDir

    /**
     * "Til dig": popular in Denmark (Netflix Top 10; TMDB per streaming service when a key is set)
     * and on the server, mixed with the user's taste. One per process so caches survive navigation.
     */
    val recommender = PopularityRecommender(
        lists = buildList {
            val netflixTop10 = PopularList { NetflixTop10Source(okHttp).fetch("DK") }
            add(
                CachedPopularList(
                    file = cacheDir.resolve("popular_netflix_top10_dk.json"),
                    json = json,
                    maxAgeMillis = 3L * 24 * 60 * 60 * 1000, // Netflix publishes weekly
                    delegate = tmdbApi?.let { TmdbIdentified(it, netflixTop10) } ?: netflixTop10,
                ),
            )
            tmdbApi?.let { tmdb ->
                for (service in DanishService.entries) {
                    for (type in PopularType.entries) {
                        add(
                            CachedPopularList(
                                file = cacheDir.resolve("popular_tmdb_${service.name}_${type.name}.json".lowercase()),
                                json = json,
                                maxAgeMillis = 24L * 60 * 60 * 1000,
                                delegate = TmdbServiceList(tmdb, service, type),
                            ),
                        )
                        // Best rated in the service's Danish catalogue: changes slowly, cached a week.
                        add(
                            CachedPopularList(
                                file = cacheDir.resolve("popular_tmdb_${service.name}_${type.name}_top.json".lowercase()),
                                json = json,
                                maxAgeMillis = 7L * 24 * 60 * 60 * 1000,
                                delegate = TmdbServiceList(tmdb, service, type, size = 20, kind = PopularKind.ALL_TIME),
                            ),
                        )
                    }
                }
            }
        },
        matcher = LibraryMatcher(
            provider = metadataProviderApi,
            pms = ::pmsApi,
            cache = matchCache,
        ),
        history = recommendationSource,
        fallback = tasteRecommender,
    )

    fun recommenderFor(mode: ForYouMode): Recommender? = when (mode) {
        ForYouMode.POPULAR -> recommender
        ForYouMode.TASTE -> tasteRecommender
        ForYouMode.OFF -> null
    }

    private val appContext = context.applicationContext

    /** Bytes used by artwork and the recommendation caches ("Ryd cache" in settings). */
    suspend fun cacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } + matchCacheFile.length()
    }

    /** Empties the artwork cache and all recommendation caches; they are rebuilt on demand. */
    suspend fun clearCaches() = withContext(Dispatchers.IO) {
        SingletonImageLoader.get(appContext).let { loader ->
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        matchCache.clear()
        resetRecommendations()
        PlexLog.i("Caches cleared")
    }

    fun resetRecommendations() {
        recommender.invalidate()
        tasteRecommender.invalidate()
    }

    // ---- TV-guide (TVTid) and "Se live" ----

    private val tvTidApi: TvTidApi = Retrofit.Builder()
        .baseUrl(TvTidApi.BASE_URL)
        .client(okHttp) // no Plex token goes to other hosts (sessionTokenFor)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TvTidApi::class.java)

    val tvGuide = TvGuideRepository(tvTidApi)
    val liveLauncher = LiveLauncher(context.applicationContext)

    // ---- Google TV "Continue watching" (phase 6) ----

    private val watchNext = WatchNextPublisher(context.applicationContext)

    /** Deep link from a Watch Next card (plexhome://play/{ratingKey}) waiting to be handled. */
    val pendingDeepLink = MutableStateFlow<String?>(null)

    fun handleIntentUri(uri: Uri?) {
        if (uri?.scheme == "plexhome" && uri.host == "play") {
            uri.lastPathSegment?.takeIf { it.isNotBlank() }?.let {
                PlexLog.i("Deep link: play $it")
                pendingDeepLink.value = it
            }
        }
    }

    private fun watchNextEntry(item: MediaItem): WatchNextEntry? {
        val server = session.value?.server ?: return null
        val landscape = item.type == MediaType.EPISODE
        val poster = imageUrls().externalPoster(if (landscape) item.landscapePath else item.posterPath, server.accessToken, landscape)
        return WatchNextEntry.from(item, poster, System.currentTimeMillis())
    }

    /** Mirrors Plex's "continue watching" into Google TV's row. */
    fun publishContinueWatching(items: List<MediaItem>) {
        appScope.launch { watchNext.sync(items.mapNotNull(::watchNextEntry).take(10)) }
    }

    fun onPlaybackStopped(item: MediaItem, positionMillis: Long, durationMillis: Long, watched: Boolean) {
        appScope.launch {
            if (watched) {
                watchNext.remove(item.ratingKey)
            } else {
                watchNextEntry(item.copy(viewOffsetMillis = positionMillis, durationMillis = durationMillis))
                    ?.let { watchNext.upsert(it) }
            }
        }
    }

    /** Requests to open the internal player; collected by AppNavigation. */
    val playerRequests = MutableSharedFlow<PlayerRequest>(extraBufferCapacity = 1)

    fun imageUrls(): ImageUrls = ImageUrls(requireServer().uri)

    private fun requireServer(): ServerConfig =
        checkNotNull(session.value?.server) { "No server selected" }

    fun imageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttp })) }
        .crossfade(150)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                .maxSizeBytes(150L * 1024 * 1024)
                .build()
        }
        .build()
}
