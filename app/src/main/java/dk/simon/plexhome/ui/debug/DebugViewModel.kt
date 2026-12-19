package dk.simon.plexhome.ui.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.data.plextv.CandidateConnection
import dk.simon.plexhome.data.plextv.PlexAccountRepository
import dk.simon.plexhome.data.plextv.ProbeResult
import dk.simon.plexhome.data.pms.PmsProbe
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.data.session.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DebugUiState(
    val server: ServerConfig? = null,
    val serverVersion: String? = null,
    val currentProbe: ProbeResult? = null,
    val allProbes: List<ProbeResult> = emptyList(),
    val running: Boolean = false,
    val error: String? = null,
)

class DebugViewModel(
    private val sessionStore: SessionStore,
    private val probe: PmsProbe,
    private val account: PlexAccountRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DebugUiState())
    val state: StateFlow<DebugUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        if (_state.value.running) return
        _state.update { it.copy(running = true, error = null) }
        viewModelScope.launch {
            try {
                val session = sessionStore.current()
                val server = session.server ?: error("Ingen server valgt")
                _state.update { it.copy(server = server) }

                val current = probe.probe(CandidateConnection(server.uri, server.connectionKind), server.accessToken)
                val version = runCatching { probe.serverInfo(server.uri, server.accessToken).mediaContainer.version }
                    .getOrNull()
                _state.update { it.copy(currentProbe = current, serverVersion = version) }

                // With a plex.tv login we can also show how every advertised connection performs.
                val accountToken = session.accountToken
                if (accountToken != null) {
                    val candidate = account.servers(accountToken)
                        .firstOrNull { it.machineIdentifier == server.machineIdentifier }
                    val results = candidate?.let { c ->
                        coroutineScope {
                            c.connections.sortedBy { it.kind.ordinal }
                                .map { conn -> async { probe.probe(conn, c.accessToken) } }
                                .awaitAll()
                        }
                    }.orEmpty()
                    _state.update { it.copy(allProbes = results) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }
}
