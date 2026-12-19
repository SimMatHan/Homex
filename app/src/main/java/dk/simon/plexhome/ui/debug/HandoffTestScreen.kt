package dk.simon.plexhome.ui.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.playback.PlaybackStrategy
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.tryRequestFocus

@Composable
fun HandoffTestScreen(viewModel: HandoffTestViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.candidates.isNotEmpty()) { if (state.candidates.isNotEmpty()) focus.tryRequestFocus() }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 36.dp)) {
            Text("Hand-off test", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Vælg en titel og kør én strategi ad gangen. Tryk Tilbage på fjernbetjeningen for at komme hertil igen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row {
                Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Titel", style = MaterialTheme.typography.titleMedium)
                    if (state.candidates.isEmpty()) Text("Henter titler …")
                    state.candidates.forEachIndexed { index, item ->
                        val label = listOfNotNull(item.title, item.episodeLabel, if (item.progress != null) "(i gang)" else null)
                            .joinToString("  ")
                        val modifier = (if (index == 0) Modifier.focusRequester(focus) else Modifier).focusOnHover()
                        if (item == state.selected) {
                            Button(onClick = { viewModel.select(item) }, modifier = modifier) { Text(label, maxLines = 1) }
                        } else {
                            OutlinedButton(onClick = { viewModel.select(item) }, modifier = modifier) { Text(label, maxLines = 1) }
                        }
                    }
                }
                Spacer(Modifier.width(32.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. Start", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = viewModel::toggleFromStart, modifier = Modifier.focusOnHover()) {
                        Text(if (state.fromStart) "Fra start: JA" else "Fra start: NEJ (genoptag)")
                    }
                    Text("3. Strategi", style = MaterialTheme.typography.titleMedium)
                    PlaybackStrategy.entries.forEach { strategy ->
                        Button(
                            onClick = { viewModel.run(strategy) },
                            enabled = !state.running && state.selected != null,
                            modifier = Modifier.focusOnHover(),
                        ) { Text("Kør: ${strategy.label}") }
                    }
                    OutlinedButton(onClick = onBack, modifier = Modifier.focusOnHover()) { Text("Tilbage") }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Log (også i adb logcat -s PlexHome)", style = MaterialTheme.typography.titleMedium)
            LazyColumn {
                items(state.log) { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
