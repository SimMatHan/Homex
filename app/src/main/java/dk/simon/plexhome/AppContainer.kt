package dk.simon.plexhome

import android.content.Context
import android.os.Build
import dk.simon.plexhome.data.PlexClientInfo
import dk.simon.plexhome.data.PlexHeadersInterceptor
import dk.simon.plexhome.data.PlexTokenProvider
import dk.simon.plexhome.data.plextv.PinLogin
import dk.simon.plexhome.data.plextv.PlexAccountRepository
import dk.simon.plexhome.data.plextv.PlexTvApi
import dk.simon.plexhome.data.plextv.ServerConnectionSelector
import dk.simon.plexhome.data.pms.PmsProbe
import dk.simon.plexhome.data.session.Session
import dk.simon.plexhome.data.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
            product = "Plex Home",
            version = BuildConfig.VERSION_NAME,
            platform = "Android",
            device = Build.MODEL ?: "Android TV",
        )
    }

    private val tokenProvider = PlexTokenProvider { url ->
        val current = session.value ?: return@PlexTokenProvider null
        if (url.host == "plex.tv" || url.host.endsWith(".plex.tv")) {
            current.accountToken
        } else {
            current.server?.accessToken
        }
    }

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(PlexHeadersInterceptor({ clientInfo }, tokenProvider))
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor { PlexLog.d(it) }.apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader(PlexHeadersInterceptor.TOKEN_HEADER)
                        redactQueryParams(PlexHeadersInterceptor.TOKEN_HEADER)
                    },
                )
            }
        }
        .build()

    val plexTvApi: PlexTvApi = Retrofit.Builder()
        .baseUrl(PlexTvApi.BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(PlexTvApi::class.java)

    val accountRepository = PlexAccountRepository(plexTvApi)
    val pmsProbe = PmsProbe(okHttp, json)
    val connectionSelector = ServerConnectionSelector(pmsProbe)

    fun newPinLogin() = PinLogin(plexTvApi)
}
