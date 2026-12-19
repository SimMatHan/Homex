package dk.simon.plexhome.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.BuildConfig
import dk.simon.plexhome.data.settings.SettingsStore
import dk.simon.plexhome.playback.PlaybackStrategy
import dk.simon.plexhome.ui.components.HxButton
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.home.ContentStart
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import dk.simon.plexhome.ui.components.tryRequestFocus
import kotlinx.coroutines.launch

/** Phase 3 settings: preferred playback. Grows into the full settings screen in phase 7. */
@Composable
fun SettingsScreen(
    settings: SettingsStore,
    onOpenHandoffTest: () -> Unit,
    onBack: (() -> Unit)?,
    serverName: String? = null,
    onOpenDebug: (() -> Unit)? = null,
    onLogout: (() -> Unit)? = null,
    autoFocus: Boolean = true,
) {
    val preferred by settings.preferredPlayback.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(preferred != null) { if (preferred != null && autoFocus) focus.tryRequestFocus() }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = ContentStart, end = 64.dp, top = 40.dp, bottom = 40.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Indstillinger", style = MaterialTheme.typography.displaySmall)
            serverName?.let {
                Text("Forbundet til $it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
            Text("Foretrukken afspilning", style = MaterialTheme.typography.titleLarge)
            Text(
                "Prøves først. Virker den ikke, prøves de andre i rækkefølgen herunder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            val current = preferred
            if (current != null) {
                val order = PlaybackStrategy.chainFor(current)
                PlaybackStrategy.entries.forEachIndexed { index, strategy ->
                    StrategyOption(
                        strategy = strategy,
                        selected = strategy == current,
                        position = order.indexOf(strategy).takeIf { it >= 0 }?.plus(1),
                        onClick = { scope.launch { settings.setPreferredPlayback(strategy) } },
                        modifier = if (index == 0) Modifier.focusRequester(focus) else Modifier,
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Værktøjer", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HxButton("Hand-off test", onClick = onOpenHandoffTest)
                onOpenDebug?.let { HxButton("Forbindelse (debug)", onClick = it) }
                onLogout?.let { logout ->
                    // Two-step logout: the first press only arms the button for a few seconds.
                    var armed by remember { mutableStateOf(false) }
                    LaunchedEffect(armed) { if (armed) { delay(4_000); armed = false } }
                    HxButton(if (armed) "Tryk igen for at logge ud" else "Log ud", onClick = { if (armed) logout() else armed = true })
                }
                onBack?.let { HxButton("Tilbage", onClick = it) }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "Homex ${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StrategyOption(
    strategy: PlaybackStrategy,
    selected: Boolean,
    position: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(0.7f).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            border = if (selected) Border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary), shape = shape) else Border.None,
            focusedBorder = Border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), shape = shape),
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (selected) "●" else "○",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(strategy.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    strategy.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(20.dp))
            Text(
                position?.let { "#$it" } ?: "kun valgt",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
