package dk.simon.plexhome.ui.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.BuildConfig
import dk.simon.plexhome.data.plextv.ProbeResult

@Composable
fun DebugScreen(viewModel: DebugViewModel, onOpenHandoffTest: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 48.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Debug: serverforbindelse", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(24.dp))

            val server = state.server
            InfoRow("Server", server?.name ?: "–")
            InfoRow("machineIdentifier", server?.machineIdentifier ?: "–", mono = true)
            InfoRow("Forbindelse", server?.let { "${it.connectionKind}  ${it.uri}" } ?: "–", mono = true)
            InfoRow("Svartid (/identity)", state.currentProbe?.describe() ?: if (state.running) "måler …" else "–")
            InfoRow("Serverversion", state.serverVersion ?: "–")
            InfoRow("App", "${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE})")
            state.error?.let { InfoRow("Fejl", it) }

            if (state.allProbes.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text("Alle forbindelser fra plex.tv", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                state.allProbes.forEach { InfoRow(it.connection.kind.name, "${it.describe()}  ${it.connection.uri}", mono = true) }
            }

            Spacer(Modifier.height(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Button(onClick = viewModel::refresh, enabled = !state.running, modifier = Modifier.focusRequester(focus)) {
                    Text(if (state.running) "Tester …" else "Test igen")
                }
                OutlinedButton(onClick = onOpenHandoffTest) { Text("Hand-off test") }
                OutlinedButton(onClick = onBack) { Text("Tilbage") }
            }
        }
    }
}

private fun ProbeResult.describe(): String =
    if (machineIdentifier != null) "OK, $elapsedMillis ms" else "fejl efter $elapsedMillis ms (${error ?: "ukendt"})"

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    Row(Modifier.padding(vertical = 6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(280.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.let { if (mono) it.copy(fontFamily = FontFamily.Monospace) else it },
        )
    }
}
