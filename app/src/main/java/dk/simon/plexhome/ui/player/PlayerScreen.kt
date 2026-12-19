package dk.simon.plexhome.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import dk.simon.plexhome.ui.components.formatDuration
import dk.simon.plexhome.ui.components.tryRequestFocus
import kotlinx.coroutines.delay

private enum class Menu { NONE, OPTIONS, AUDIO, SUBTITLES }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onExit: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) onExit() }
    // Leaving the app (Home button, screensaver) must not keep playing in the background.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onBackground() }

    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var menu by remember { mutableStateOf(Menu.NONE) }
    var position by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    val rootFocus = remember { FocusRequester() }

    fun touch() {
        controlsVisible = true
        lastInteraction = System.currentTimeMillis()
    }

    // Poll position for the progress bar; hide controls after 4 s of no input while playing.
    LaunchedEffect(Unit) {
        while (true) {
            position = viewModel.position()
            playing = viewModel.player.isPlaying
            if (playing && menu == Menu.NONE && System.currentTimeMillis() - lastInteraction > 4_000) {
                controlsVisible = false
            }
            delay(250)
        }
    }
    // Root keeps focus whenever no menu/prompt owns it, so D-pad keys reach the handler below.
    val overlayHasFocus = menu != Menu.NONE || state.nextCountdown != null || state.error != null
    LaunchedEffect(overlayHasFocus) { if (!overlayHasFocus) rootFocus.tryRequestFocus() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (overlayHasFocus) {
                    // Back closes a menu instead of leaving the player.
                    if (event.key == Key.Back && event.type == KeyEventType.KeyUp && menu != Menu.NONE) {
                        menu = Menu.NONE
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent event.key != Key.Back
                val repeat = event.nativeKeyEvent.repeatCount
                // Holding left/right speeds up: 10 s steps, then 30 s, then 60 s.
                val step = when {
                    repeat > 15 -> 60_000L
                    repeat > 5 -> 30_000L
                    else -> PlayerViewModel.SEEK_STEP_MS
                }
                touch()
                when (event.nativeKeyEvent.keyCode) {
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER,
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, AndroidKeyEvent.KEYCODE_SPACE -> {
                        if (repeat == 0) {
                            // During the intro, OK skips it (shown in the pill); otherwise play/pause.
                            if (state.inIntro) viewModel.skipIntro() else viewModel.togglePlayPause()
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> { viewModel.player.play(); true }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> { viewModel.player.pause(); true }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> { viewModel.seekBy(-step); true }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> { viewModel.seekBy(step); true }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> { viewModel.seekBy(-30_000); true }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { viewModel.seekBy(30_000); true }
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> { menu = Menu.OPTIONS; true }
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> true
                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    isFocusable = false
                    keepScreenOn = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = viewModel.player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (state.loading && state.error == null) {
            Text(
                if (state.mode == StreamMode.HLS) "Serveren omkoder videoen …" else "Indlæser …",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        AnimatedVisibility(controlsVisible || !playing, enter = fadeIn(), exit = fadeOut()) {
            Controls(state, position, viewModel.duration(), playing)
        }

        if (state.inIntro && state.nextCountdown == null) {
            Pill("OK: Spring intro over", Modifier.align(Alignment.BottomEnd).padding(48.dp))
        }

        state.nextCountdown?.let { seconds ->
            NextEpisodePrompt(state, seconds, viewModel::playNextEpisode, viewModel::cancelNextEpisode, Modifier.align(Alignment.BottomEnd))
        }

        when (menu) {
            Menu.NONE -> {}
            Menu.OPTIONS -> OptionsMenu(
                state = state,
                onAudio = { menu = Menu.AUDIO },
                onSubtitles = { menu = Menu.SUBTITLES },
                onPlexApp = { menu = Menu.NONE; viewModel.openInPlexApp() },
                onClose = { menu = Menu.NONE },
            )
            Menu.AUDIO -> TrackMenu(
                title = "Lyd",
                options = state.audioTracks,
                offSelected = null,
                onSelect = { viewModel.selectTrack(it); menu = Menu.NONE },
                onOff = null,
            )
            Menu.SUBTITLES -> TrackMenu(
                title = "Undertekster",
                options = state.subtitleTracks,
                offSelected = state.subtitlesOff,
                onSelect = { viewModel.selectTrack(it); menu = Menu.NONE },
                onOff = { viewModel.subtitlesOff(); menu = Menu.NONE },
            )
        }

        state.error?.let { ErrorPanel(it, onPlexApp = viewModel::openInPlexApp, onExit = onExit) }
    }
}

@Composable
private fun Controls(state: PlayerUiState, position: Long, duration: Long, playing: Boolean) {
    val item = state.info?.item
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(horizontal = 56.dp, vertical = 36.dp),
        ) {
            if (item != null) {
                Text(item.title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                val sub = listOfNotNull(item.episodeLabel, item.episodeTitle).joinToString("  ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.8f))
            }
            Spacer(Modifier.height(16.dp))
            val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(6.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (playing) "▶" else "❚❚", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.width(16.dp))
                Text(clock(position), style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.weight(1f))
                Text(
                    "◀ ▶ spol  ·  ▲ lyd og undertekster  ·  " +
                        (formatDuration(duration - position)?.let { "$it tilbage" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                )
                Spacer(Modifier.width(16.dp))
                Text(clock(duration), style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            if (state.mode == StreamMode.HLS) {
                Text(
                    "Omkodes af serveren (direkte afspilning var ikke mulig)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
    }
}

@Composable
private fun NextEpisodePrompt(
    state: PlayerUiState,
    seconds: Int,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val next = state.nextEpisode ?: return
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    Column(
        modifier
            .padding(48.dp)
            .width(460.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.85f))
            .padding(24.dp),
    ) {
        Text("Næste afsnit om $seconds sek.", style = MaterialTheme.typography.titleLarge, color = Color.White)
        Text(
            listOfNotNull(next.episodeLabel, next.episodeTitle).joinToString("  "),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = onPlayNow, modifier = Modifier.focusRequester(focus)) { Text("Afspil nu") }
            OutlinedButton(onClick = onCancel) { Text("Annuller") }
        }
    }
}

@Composable
private fun OptionsMenu(
    state: PlayerUiState,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onPlexApp: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    SidePanel("Indstillinger") {
        val audio = state.audioTracks.firstOrNull { it.selected }?.label ?: "–"
        val subs = if (state.subtitlesOff) "Fra" else state.subtitleTracks.firstOrNull { it.selected }?.label ?: "–"
        Button(onClick = onAudio, modifier = Modifier.focusRequester(focus).fillMaxWidth()) { Text("Lyd: $audio") }
        Button(onClick = onSubtitles, modifier = Modifier.fillMaxWidth()) { Text("Undertekster: $subs") }
        OutlinedButton(onClick = onPlexApp, modifier = Modifier.fillMaxWidth()) { Text("Åbn i Plex-appen") }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Luk") }
    }
}

@Composable
private fun TrackMenu(
    title: String,
    options: List<TrackOption>,
    offSelected: Boolean?,
    onSelect: (TrackOption) -> Unit,
    onOff: (() -> Unit)?,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    SidePanel(title) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onOff != null) {
                item {
                    Button(onClick = onOff, modifier = Modifier.focusRequester(focus).fillMaxWidth()) {
                        Text((if (offSelected == true) "● " else "○ ") + "Fra")
                    }
                }
            }
            items(options) { option ->
                val modifier = if (onOff == null && option == options.first()) Modifier.focusRequester(focus) else Modifier
                Button(onClick = { onSelect(option) }, modifier = modifier.fillMaxWidth()) {
                    Text((if (option.selected && offSelected != true) "● " else "○ ") + option.label)
                }
            }
            if (options.isEmpty()) item { Text("Ingen spor", color = Color.White) }
        }
    }
}

@Composable
private fun SidePanel(title: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .padding(32.dp)
                .width(420.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.9f))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White)
            content()
            Text("Tilbage: luk", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.75f))
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

@Composable
private fun ErrorPanel(message: String, onPlexApp: () -> Unit, onExit: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(message, style = MaterialTheme.typography.titleLarge, color = Color.White)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Button(onClick = onPlexApp, modifier = Modifier.focusRequester(focus)) { Text("Åbn i Plex-appen") }
                OutlinedButton(onClick = onExit) { Text("Tilbage") }
            }
        }
    }
}

private fun clock(millis: Long): String {
    val total = (millis.coerceAtLeast(0) / 1000).toInt()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
