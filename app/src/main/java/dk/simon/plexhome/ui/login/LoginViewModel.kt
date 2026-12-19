package dk.simon.plexhome.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.plextv.PinLogin
import dk.simon.plexhome.data.plextv.PinLoginEvent
import dk.simon.plexhome.data.plextv.PlexAccountRepository
import dk.simon.plexhome.data.plextv.ServerCandidate
import dk.simon.plexhome.data.plextv.ServerConnectionSelector
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.data.session.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ServerChoice(val name: String, val machineIdentifier: String, val owned: Boolean)

sealed interface LoginUiState {
    data object Starting : LoginUiState
    data class ShowCode(val code: String) : LoginUiState
    data object Connecting : LoginUiState
    data class ChooseServer(val servers: List<ServerChoice>) : LoginUiState
    data class Error(val message: String) : LoginUiState
}

/**
 * PIN login → token validation → server discovery → connection selection.
 * When a server is saved, the session flow flips to logged-in and navigation moves on.
 */
class LoginViewModel(
    private val pinLogin: PinLogin,
    private val account: PlexAccountRepository,
    private val selector: ServerConnectionSelector,
    private val sessionStore: SessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow<LoginUiState>(LoginUiState.Starting)
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var candidates: List<ServerCandidate> = emptyList()

    init {
        start()
    }

    fun retry() = start()

    private fun start() {
        job?.cancel()
        _state.value = LoginUiState.Starting
        job = viewModelScope.launch {
            runCatchingUi("Kunne ikke kontakte plex.tv. Tjek internetforbindelsen.") {
                // Reuse a stored account token (e.g. after a failed server connect) instead of a new PIN.
                val stored = sessionStore.current().accountToken
                if (stored != null && runCatching { account.validateToken(stored) }.isSuccess) {
                    PlexLog.i("Reusing stored account token")
                    discoverServers(stored)
                    return@runCatchingUi
                }
                pinLogin.run().collect { event ->
                    when (event) {
                        is PinLoginEvent.CodeReady -> _state.value = LoginUiState.ShowCode(event.code)
                        is PinLoginEvent.Authorized -> onAuthorized(event.authToken)
                    }
                }
            }
        }
    }

    private suspend fun onAuthorized(token: String) {
        _state.value = LoginUiState.Connecting
        val user = account.validateToken(token)
        PlexLog.i("Logged in to plex.tv as user id=${user.id}")
        sessionStore.saveAccountToken(token)
        discoverServers(token)
    }

    private suspend fun discoverServers(token: String) {
        _state.value = LoginUiState.Connecting
        candidates = account.servers(token)
        PlexLog.i("Found ${candidates.size} server(s)")
        when (candidates.size) {
            0 -> _state.value = LoginUiState.Error(
                "Din Plex-konto har ikke adgang til nogen servere. Bed ejeren om at dele et bibliotek med dig.",
            )
            1 -> connect(candidates.single())
            else -> _state.value = LoginUiState.ChooseServer(
                candidates.map { ServerChoice(it.name, it.machineIdentifier, it.owned) },
            )
        }
    }

    fun chooseServer(choice: ServerChoice) {
        val candidate = candidates.firstOrNull { it.machineIdentifier == choice.machineIdentifier } ?: return
        job?.cancel()
        job = viewModelScope.launch {
            runCatchingUi("Kunne ikke forbinde til ${candidate.name}.") { connect(candidate) }
        }
    }

    private suspend fun connect(server: ServerCandidate) {
        _state.value = LoginUiState.Connecting
        val selected = selector.select(server)
        if (selected == null) {
            _state.value = LoginUiState.Error(
                "Kunne ikke nå \"${server.name}\". Serveren er måske slukket. Prøv igen om lidt.",
            )
            return
        }
        PlexLog.i("Using ${selected.connection.kind} connection to ${server.name} (${selected.elapsedMillis} ms)")
        sessionStore.saveServer(
            ServerConfig(
                name = server.name,
                machineIdentifier = server.machineIdentifier,
                uri = selected.connection.uri,
                accessToken = server.accessToken,
                connectionKind = selected.connection.kind,
            ),
        )
    }

    private suspend fun runCatchingUi(message: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PlexLog.e("Login failed", e)
            _state.value = LoginUiState.Error(message)
        }
    }
}
