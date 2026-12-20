package dk.simon.plexhome.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.BuildConfig
import dk.simon.plexhome.data.ServerStatus
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.data.settings.ForYouMode
import dk.simon.plexhome.data.settings.SettingsStore
import dk.simon.plexhome.playback.PlaybackStrategy
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.home.ContentStart
import dk.simon.plexhome.ui.theme.Homex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

/** Everything the settings page can do; wired up in AppNavigation. */
class SettingsActions(
    val reconnect: () -> Unit,
    val cacheSizeBytes: suspend () -> Long,
    val clearCaches: suspend () -> Unit,
    val openHandoffTest: () -> Unit,
    val openDebug: () -> Unit,
    val logout: () -> Unit,
)

@Composable
fun SettingsScreen(
    settings: SettingsStore,
    server: ServerConfig,
    status: ServerStatus,
    checking: Boolean,
    actions: SettingsActions,
) {
    val playback by settings.preferredPlayback.collectAsStateWithLifecycle(initialValue = null)
    val forYou by settings.forYouMode.collectAsStateWithLifecycle(initialValue = null)
    val minScore by settings.minScore.collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MIN_SCORE)
    val scope = rememberCoroutineScope()

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = ContentStart, end = 64.dp, top = 40.dp, bottom = 64.dp),
        ) {
            Text("Indstillinger", style = MaterialTheme.typography.displaySmall)

            Section("Server")
            SettingRow(
                title = server.name.ifBlank { "Plex-server" },
                subtitle = buildString {
                    append(if (status == ServerStatus.OK) "Forbundet" else "Kan ikke nås lige nu")
                    append(" · ").append(connectionLabel(server.connectionKind))
                    server.uri.toHttpUrlOrNull()?.host?.let { append(" · ").append(it) }
                },
                trailing = if (checking) "Leder …" else "Find forbindelse igen",
                onClick = { if (!checking) actions.reconnect() },
            )

            Section("Afspilning", "Prøves først. Virker den ikke, prøves de næste i rækkefølge.")
            val currentPlayback = playback
            if (currentPlayback != null) {
                val order = PlaybackStrategy.chainFor(currentPlayback)
                PlaybackStrategy.entries.forEach { strategy ->
                    SettingRow(
                        title = strategy.label,
                        subtitle = strategy.description,
                        selected = strategy == currentPlayback,
                        trailing = order.indexOf(strategy).takeIf { it >= 0 }?.let { "#${it + 1}" } ?: "kun valgt",
                        onClick = { scope.launch { settings.setPreferredPlayback(strategy) } },
                    )
                }
            }

            Section("Til dig på Hjem")
            val currentForYou = forYou
            if (currentForYou != null) {
                ForYouMode.entries.forEach { mode ->
                    SettingRow(
                        title = mode.label,
                        subtitle = mode.description,
                        selected = mode == currentForYou,
                        onClick = { scope.launch { settings.setForYouMode(mode) } },
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("Mindste score", style = MaterialTheme.typography.titleMedium, color = Homex.TextPrimary)
            Text(
                "Anbefalinger, Top 10 og \"Fordi du så\" viser kun titler med mindst denne IMDb-score " +
                    "(TMDB, hvis serveren ikke har IMDb). Titler uden score – fx talkshows og reality – skjules.",
                style = MaterialTheme.typography.bodyMedium,
                color = Homex.TextSecondary,
                modifier = Modifier.fillMaxWidth(0.78f),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsStore.MinScoreChoices.forEach { choice ->
                    ScoreChip(
                        label = choice?.let { "Over " + String.format(Locale.forLanguageTag("da-DK"), "%.1f", it) } ?: "Alle",
                        selected = choice == minScore,
                        onClick = { scope.launch { settings.setMinScore(choice) } },
                    )
                }
            }

            Section("Lager")
            var cacheSize by remember { mutableStateOf<Long?>(null) }
            var cleared by remember { mutableStateOf<Long?>(null) }
            LaunchedEffect(cleared) { cacheSize = actions.cacheSizeBytes() }
            SettingRow(
                title = "Ryd cache",
                subtitle = cleared?.let { "Ryddet – ${formatBytes(it)} frigjort. Billeder og anbefalinger hentes igen efter behov." }
                    ?: cacheSize?.let { "Billeder og anbefalinger fylder ${formatBytes(it)}. De hentes igen efter behov." }
                    ?: "Beregner …",
                onClick = {
                    scope.launch {
                        val before = actions.cacheSizeBytes()
                        actions.clearCaches()
                        cleared = (before - actions.cacheSizeBytes()).coerceAtLeast(0)
                    }
                },
            )

            Section("Avanceret")
            SettingRow("Hand-off test", "Prøv alle måder at starte afspilning i Plex-appen på.", onClick = actions.openHandoffTest)
            SettingRow("Forbindelse (debug)", "Serverens adresser, svartider og fejl.", onClick = actions.openDebug)

            Section("Konto")
            // Two-step logout: the first press only arms the row for a few seconds.
            var armed by remember { mutableStateOf(false) }
            LaunchedEffect(armed) {
                if (armed) {
                    delay(4_000)
                    armed = false
                }
            }
            SettingRow(
                title = if (armed) "Tryk igen for at logge ud" else "Log ud",
                subtitle = "Du skal logge ind med en kode fra plex.tv/link igen bagefter.",
                onClick = { if (armed) actions.logout() else armed = true },
            )

            Spacer(Modifier.height(32.dp))
            Text(
                "Homex ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})",
                style = MaterialTheme.typography.bodyMedium,
                color = Homex.TextSecondary,
            )
        }
    }
}

@Composable
private fun Section(title: String, description: String? = null) {
    Spacer(Modifier.height(32.dp))
    Text(title, style = MaterialTheme.typography.titleLarge, color = Homex.TextPrimary)
    description?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, style = MaterialTheme.typography.bodyMedium, color = Homex.TextSecondary)
    }
    Spacer(Modifier.height(10.dp))
}

/** One row: optional radio dot, title + explanation, optional value on the right. White on focus. */
@Composable
private fun SettingRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean? = null,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(0.78f).padding(vertical = 3.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.06f),
            contentColor = Homex.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected != null) {
                RadioDot(selected)
                Spacer(Modifier.width(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.72f))
                }
            }
            trailing?.let {
                Spacer(Modifier.width(20.dp))
                Text(it, style = MaterialTheme.typography.labelLarge, color = LocalContentColor.current.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
private fun RadioDot(selected: Boolean) {
    val color = LocalContentColor.current
    Box(
        Modifier.size(22.dp).border(2.dp, if (selected) Homex.Violet else color.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(12.dp).background(Homex.Violet, CircleShape))
    }
}

private fun connectionLabel(kind: ConnectionKind) = when (kind) {
    ConnectionKind.LOCAL -> "lokalt netværk"
    ConnectionKind.REMOTE -> "over internettet"
    ConnectionKind.RELAY -> "via Plex relay (langsommere)"
    ConnectionKind.MANUAL -> "manuel adresse"
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.forLanguageTag("da-DK"), "%.1f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.forLanguageTag("da-DK"), "%.0f MB", bytes / (1024.0 * 1024))
    bytes >= 1024 -> "${bytes / 1024} kB"
    else -> "$bytes B"
}

@Composable
private fun ScoreChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Surface(
        onClick = onClick,
        modifier = Modifier.height(44.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Homex.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .then(if (selected) Modifier.background(Homex.BrandGradient, shape) else Modifier.background(Color.White.copy(alpha = 0.08f), shape))
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}
