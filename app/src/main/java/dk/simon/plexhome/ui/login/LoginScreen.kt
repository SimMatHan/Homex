package dk.simon.plexhome.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onManualSetup: () -> Unit,
    /** Why the user was logged out automatically (expired token, revoked share), if so. */
    notice: String? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize(), shape = RectangleShape) {
        Box(Modifier.fillMaxSize().padding(64.dp), contentAlignment = Alignment.Center) {
            notice?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleLarge,
                    color = dk.simon.plexhome.ui.theme.Homex.Pink,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
            when (val s = state) {
                LoginUiState.Starting -> Message("Henter kode fra plex.tv …")
                is LoginUiState.ShowCode -> CodeContent(s.code, onManualSetup)
                LoginUiState.Connecting -> Message("Logget ind. Finder din Plex-server …")
                is LoginUiState.ChooseServer -> ServerChooser(s.servers, viewModel::chooseServer)
                is LoginUiState.Error -> ErrorContent(s.message, viewModel::retry, onManualSetup)
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun CodeContent(code: String, onManualSetup: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Log ind på Plex", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(16.dp))
        Text(
            "Gå til plex.tv/link på din telefon og indtast koden",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(40.dp))
        Box(
            Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
                .padding(horizontal = 56.dp, vertical = 24.dp),
        ) {
            Text(
                code,
                fontSize = 96.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 16.sp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Koden fornyes automatisk, hvis den udløber.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(40.dp))
        OutlinedButton(onClick = onManualSetup) { Text("Manuel opsætning") }
    }
}

@Composable
private fun ServerChooser(servers: List<ServerChoice>, onChoose: (ServerChoice) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.width(720.dp)) {
        Text("Vælg Plex-server", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(24.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(4.dp)) {
            items(servers, key = { it.machineIdentifier }) { server ->
                val modifier = if (server == servers.first()) Modifier.focusRequester(focus) else Modifier
                ListItem(
                    selected = false,
                    onClick = { onChoose(server) },
                    headlineContent = { Text(server.name, style = MaterialTheme.typography.titleLarge) },
                    supportingContent = { Text(if (server.owned) "Din server" else "Delt med dig") },
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit, onManualSetup: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Noget gik galt", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(focus)) { Text("Prøv igen") }
            OutlinedButton(onClick = onManualSetup) { Text("Manuel opsætning") }
        }
    }
}
