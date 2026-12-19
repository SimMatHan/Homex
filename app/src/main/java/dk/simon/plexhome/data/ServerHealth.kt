package dk.simon.plexhome.data

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.plextv.SelectedConnection
import dk.simon.plexhome.data.plextv.ServerCandidate
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.data.session.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

enum class ServerStatus { OK, UNREACHABLE }

/** Result of asking plex.tv whether the account token still works. */
enum class AccountCheck { VALID, EXPIRED, UNKNOWN }

/**
 * Watches the traffic to the Plex server and repairs what it can:
 *
 * - **Network failure** (server down, friend's IP changed, Wi-Fi gone): probe the current address;
 *   if it is dead, ask plex.tv for the server's connections again and switch to one that answers.
 *   Only when that fails too is the server shown as [ServerStatus.UNREACHABLE]; while it is, the
 *   check repeats every [retryDelayMillis].
 * - **401 Unauthorized**: if plex.tv rejects the account token, the session is cleared (back to
 *   login with [logout]'s message). If the account is fine, the server's own token is refreshed
 *   via plex.tv; a second 401 right after that also logs out (the share was probably revoked).
 *
 * [generation] increases whenever the connection changed or recovered, so screens can reload.
 */
class ServerHealth(
    private val scope: CoroutineScope,
    private val session: () -> Session?,
    private val probe: suspend (ServerConfig) -> Boolean,
    private val checkAccount: suspend (accountToken: String) -> AccountCheck,
    private val servers: suspend (accountToken: String) -> List<ServerCandidate>,
    private val select: suspend (ServerCandidate) -> SelectedConnection?,
    private val saveServer: suspend (ServerConfig) -> Unit,
    private val logout: suspend (message: String) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val retryDelayMillis: Long = 30_000,
) {
    private val _status = MutableStateFlow(ServerStatus.OK)
    val status: StateFlow<ServerStatus> = _status.asStateFlow()

    private val _generation = MutableStateFlow(0)
    val generation: StateFlow<Int> = _generation.asStateFlow()

    private val _checking = MutableStateFlow(false)
    /** A check started by the user is running (for the "Prøver …" label). */
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private val mutex = Mutex()
    private var checkJob: Job? = null
    private var retryJob: Job? = null
    private var tokenRefreshedAt: Long? = null

    /** True for requests to the currently selected server (not plex.tv, TMDB, …). */
    fun isServerUrl(url: HttpUrl): Boolean = isSameOrigin(url, session()?.server?.uri)

    fun onNetworkFailure() = launchCheck { checkConnection() }

    fun onUnauthorized() = launchCheck { handleUnauthorized() }

    /** Any successful answer from the server proves it is reachable again. */
    fun onServerResponse() {
        if (_status.value == ServerStatus.UNREACHABLE) recovered()
    }

    /** "Prøv igen" on the offline screen, and "Find forbindelse igen" in settings. */
    fun retryNow() = launchCheck(force = true) { checkConnection(forceReconnect = true) }

    private fun launchCheck(force: Boolean = false, block: suspend () -> Unit) {
        if (session()?.isLoggedIn != true) return
        if (!force && checkJob?.isActive == true) return
        checkJob = scope.launch {
            if (force) _checking.value = true
            try {
                mutex.withLock { block() }
            } finally {
                if (force) _checking.value = false
            }
        }
    }

    private suspend fun checkConnection(forceReconnect: Boolean = false) {
        val server = session()?.server ?: return
        if (!forceReconnect && probe(server)) {
            if (_status.value == ServerStatus.UNREACHABLE) recovered()
            return
        }
        when (reconnect(server)) {
            Reconnect.SAME, Reconnect.CHANGED -> if (_status.value == ServerStatus.UNREACHABLE) recovered()
            Reconnect.FAILED -> markUnreachable()
            Reconnect.LOGGED_OUT -> Unit
        }
    }

    private suspend fun handleUnauthorized() {
        val current = session() ?: return
        val server = current.server ?: return
        val token = current.accountToken
        if (token == null) {
            // Set up manually with a server token; nothing to refresh it from.
            logout("Serveren afviste adgangen. Log ind igen.")
            return
        }
        when (checkAccount(token)) {
            AccountCheck.EXPIRED -> logout("Din Plex-login er udløbet. Log ind igen.")
            AccountCheck.UNKNOWN -> Unit // plex.tv unreachable: try again on the next 401.
            AccountCheck.VALID -> {
                if (tokenRefreshedAt?.let { clock() - it < 60_000 } == true) {
                    logout("Serveren afviser stadig adgangen. Log ind igen.")
                    return
                }
                tokenRefreshedAt = clock()
                reconnect(server)
            }
        }
    }

    private enum class Reconnect { SAME, CHANGED, FAILED, LOGGED_OUT }

    private suspend fun reconnect(server: ServerConfig): Reconnect {
        val token = session()?.accountToken ?: return Reconnect.FAILED
        val candidates = try {
            servers(token)
        } catch (e: IOException) {
            PlexLog.w("Reconnect: plex.tv unreachable", e)
            return Reconnect.FAILED
        } catch (e: Exception) {
            if (e is retrofit2.HttpException && e.code() == 401) {
                logout("Din Plex-login er udløbet. Log ind igen.")
                return Reconnect.LOGGED_OUT
            }
            PlexLog.w("Reconnect: resources failed", e)
            return Reconnect.FAILED
        }
        val candidate = candidates.firstOrNull { it.machineIdentifier == server.machineIdentifier }
        if (candidate == null) {
            logout("\"${server.name}\" er ikke længere delt med din Plex-konto.")
            return Reconnect.LOGGED_OUT
        }
        val selected = select(candidate) ?: return Reconnect.FAILED
        val updated = server.copy(
            name = candidate.name,
            uri = selected.connection.uri,
            accessToken = candidate.accessToken,
            connectionKind = selected.connection.kind,
        )
        if (updated == server) return Reconnect.SAME
        PlexLog.i("Reconnect: now using ${updated.connectionKind} ${updated.uri}")
        saveServer(updated)
        _generation.value++
        return Reconnect.CHANGED
    }

    private fun markUnreachable() {
        if (_status.value != ServerStatus.UNREACHABLE) PlexLog.w("Server unreachable")
        _status.value = ServerStatus.UNREACHABLE
        if (retryJob?.isActive == true) return
        retryJob = scope.launch {
            while (_status.value == ServerStatus.UNREACHABLE) {
                delay(retryDelayMillis)
                if (_status.value != ServerStatus.UNREACHABLE) break
                mutex.withLock { checkConnection() }
            }
        }
    }

    private fun recovered() {
        PlexLog.i("Server reachable again")
        _status.value = ServerStatus.OK
        retryJob?.cancel()
        _generation.value++
    }
}

/** True when [url] goes to the same scheme, host and port as [baseUri]. */
fun isSameOrigin(url: HttpUrl, baseUri: String?): Boolean {
    val base = baseUri?.toHttpUrlOrNull() ?: return false
    return url.scheme == base.scheme && url.host == base.host && url.port == base.port
}

/**
 * Reports network failures, 401s and successful server answers to [ServerHealth].
 * Cancelled calls (a screen was left) are not failures.
 */
class ServerHealthInterceptor(private val health: () -> ServerHealth) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val toServer = health().isServerUrl(request.url)
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            if (toServer && !chain.call().isCanceled()) health().onNetworkFailure()
            throw e
        }
        val hadToken = request.header(PlexHeadersInterceptor.TOKEN_HEADER) != null ||
            request.url.queryParameter(PlexHeadersInterceptor.TOKEN_HEADER) != null
        when {
            response.code == 401 && hadToken -> health().onUnauthorized()
            toServer && response.isSuccessful -> health().onServerResponse()
        }
        return response
    }
}
