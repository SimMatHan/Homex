package dk.simon.plexhome.ui.settings

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.PmsProbe
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.data.session.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class ManualSetupUiState(
    val busy: Boolean = false,
    val message: String? = null,
)

class ManualSetupViewModel(
    private val probe: PmsProbe,
    private val sessionStore: SessionStore,
) : ViewModel() {

    val url = TextFieldState()
    val token = TextFieldState()

    private val _state = MutableStateFlow(ManualSetupUiState())
    val state: StateFlow<ManualSetupUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            sessionStore.current().server?.let { url.setTextAndPlaceCursorAtEnd(it.uri) }
        }
    }

    fun save() {
        val serverUrl = normalizeServerUrl(url.text.toString())
        val serverToken = token.text.toString().trim()
        if (serverUrl == null) {
            _state.update { it.copy(message = "Ugyldig URL. Den skal ligne http://192.168.1.10:32400") }
            return
        }
        if (serverToken.isEmpty()) {
            _state.update { it.copy(message = "Indtast dit Plex-token.") }
            return
        }
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                val info = probe.serverInfo(serverUrl, serverToken).mediaContainer
                PlexLog.i("Manual setup: reached ${info.friendlyName} at $serverUrl")
                sessionStore.saveServer(
                    ServerConfig(
                        name = info.friendlyName,
                        machineIdentifier = info.machineIdentifier,
                        uri = serverUrl,
                        accessToken = serverToken,
                        connectionKind = ConnectionKind.MANUAL,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlexLog.w("Manual setup failed for $serverUrl", e)
                _state.update {
                    it.copy(busy = false, message = "Kunne ikke forbinde: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }
    }
}

/** Accepts "192.168.1.10:32400", "http://host:32400/" etc. Returns null if it cannot be a URL. */
internal fun normalizeServerUrl(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
    val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
    // HttpUrl only accepts http/https with a valid host.
    val url = withScheme.toHttpUrlOrNull() ?: return null
    return "${url.scheme}://${url.host}:${url.port}${url.encodedPath.trimEnd('/')}"
}
