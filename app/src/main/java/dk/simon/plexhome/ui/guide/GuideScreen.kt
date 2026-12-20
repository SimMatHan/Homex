package dk.simon.plexhome.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.tvguide.TvChannel
import dk.simon.plexhome.tvguide.TvProgram
import dk.simon.plexhome.ui.components.HxBadge
import dk.simon.plexhome.ui.components.HxButton
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.ProgressBar
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.home.ContentStart
import dk.simon.plexhome.ui.theme.Homex
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val Danish: Locale = Locale.forLanguageTag("da-DK")
internal val Copenhagen: ZoneId = ZoneId.of("Europe/Copenhagen")
private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm", Danish)
private val LongDate = DateTimeFormatter.ofPattern("EEEE d. MMMM", Danish)
private val ShortDate = DateTimeFormatter.ofPattern("EEE d.", Danish)

internal fun Instant.clock(): String = TimeFormat.format(atZone(Copenhagen))
internal fun TvProgram.span(): String = "${start.clock()}–${end.clock()}"
internal fun LocalDate.chipLabel(today: LocalDate): String = when (this) {
    today -> "I dag"
    today.plusDays(1) -> "I morgen"
    else -> ShortDate.format(this).replaceFirstChar { it.uppercase() }
}

private val CardShape = RoundedCornerShape(10.dp)
private const val NEXT_CARDS = 5

/** "TV-guide": a row per channel with what is on now (OK = watch live) and what comes next. */
@Composable
fun GuideScreen(
    viewModel: GuideViewModel,
    onWatchLive: (TvChannel) -> Unit,
    onOpenChannel: (TvChannel) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var detailsFor by remember { mutableStateOf<Pair<TvChannel, TvProgram>?>(null) }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(start = ContentStart, top = 36.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("TV-guide", style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.width(18.dp))
                    Text(
                        LongDate.format(state.now.atZone(Copenhagen)).replaceFirstChar { it.uppercase() } + " · " + state.now.clock(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Homex.TextTertiary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                when {
                    state.loading && state.channels.isEmpty() -> Text("Henter tv-guiden …", color = Homex.TextTertiary)
                    state.error != null && state.channels.isEmpty() -> Column {
                        Text(state.error.orEmpty(), style = MaterialTheme.typography.titleLarge, color = Homex.TextSecondary)
                        Spacer(Modifier.height(16.dp))
                        HxButton("Prøv igen", onClick = viewModel::retry)
                    }
                    else -> ChannelList(
                        channels = state.channels,
                        programs = state.programs,
                        now = state.now,
                        lastFocused = viewModel.lastFocused,
                        onFocus = { viewModel.lastFocused = it },
                        onWatchLive = onWatchLive,
                        onDetails = { channel, program -> detailsFor = channel to program },
                        onOpenChannel = onOpenChannel,
                    )
                }
            }
            detailsFor?.let { (channel, program) ->
                ProgramDialog(
                    channel = channel,
                    program = program,
                    now = state.now,
                    loadDetails = viewModel::details,
                    onWatchLive = { onWatchLive(channel) },
                    onDismiss = { detailsFor = null },
                )
            }
        }
    }
}

@Composable
private fun ChannelList(
    channels: List<TvChannel>,
    programs: Map<String, List<TvProgram>>,
    now: Instant,
    lastFocused: String?,
    onFocus: (String) -> Unit,
    onWatchLive: (TvChannel) -> Unit,
    onDetails: (TvChannel, TvProgram) -> Unit,
    onOpenChannel: (TvChannel) -> Unit,
) {
    // Back from a channel page: focus where the user was.
    val restore = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (lastFocused == null) return@LaunchedEffect
        repeat(15) {
            delay(32)
            if (restore.tryRequestFocus()) return@LaunchedEffect
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 64.dp, end = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(channels, key = { it.id }) { channel ->
            val upcoming = programs[channel.id].orEmpty().filterNot { it.hasEndedAt(now) }
            val current = upcoming.firstOrNull { it.isOnAt(now) }
            val next = upcoming.filterNot { it == current }.take(NEXT_CARDS)
            fun mod(key: String) = if (key == lastFocused) Modifier.focusRequester(restore) else Modifier
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(channel, Modifier.width(96.dp))
                Spacer(Modifier.width(14.dp))
                LazyRow(
                    modifier = Modifier.focusRestorer(),
                    contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "now") {
                        val key = "${channel.id}/now"
                        NowCard(
                            channel, current, now,
                            onClick = { onWatchLive(channel) },
                            onLongClick = current?.let { { onDetails(channel, it) } },
                            modifier = mod(key).onFocusChanged { if (it.isFocused) onFocus(key) },
                        )
                    }
                    items(next, key = { it.id + it.start }) { program ->
                        val key = "${channel.id}/${program.id}"
                        NextCard(
                            program,
                            onClick = { onDetails(channel, program) },
                            modifier = mod(key).onFocusChanged { if (it.isFocused) onFocus(key) },
                        )
                    }
                    item(key = "day") {
                        val key = "${channel.id}/day"
                        DayCard(
                            onClick = { onOpenChannel(channel) },
                            modifier = mod(key).onFocusChanged { if (it.isFocused) onFocus(key) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChannelLogo(channel: TvChannel, modifier: Modifier = Modifier, height: Int = 52) {
    Box(
        modifier
            .height(height.dp)
            .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (channel.logoUrl != null) {
            AsyncImage(channel.logoUrl, contentDescription = channel.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

@Composable
private fun GuideCard(
    width: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    highlight: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.width(width.dp).height(96.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(CardShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            border = if (highlight) Border(BorderStroke(1.dp, Homex.Violet.copy(alpha = 0.6f)), shape = CardShape) else Border.None,
            focusedBorder = Border(BorderStroke(3.dp, Homex.Focus), shape = CardShape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (highlight) Homex.SurfaceRaised else Homex.Surface,
            contentColor = Homex.TextPrimary,
            focusedContainerColor = Homex.SurfaceRaised,
            focusedContentColor = Homex.TextPrimary,
        ),
    ) { content() }
}

/** What is on now: time, title, progress; OK opens the channel's app. */
@Composable
private fun NowCard(
    channel: TvChannel,
    program: TvProgram?,
    now: Instant,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    GuideCard(width = 330, onClick = onClick, onLongClick = onLongClick, modifier = modifier, highlight = true) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HxBadge("NU", highlight = true)
                    if (program?.live == true) {
                        Spacer(Modifier.width(6.dp))
                        LiveBadge()
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(program?.span().orEmpty(), style = MaterialTheme.typography.labelLarge, color = Homex.TextSecondary)
                    Spacer(Modifier.weight(1f))
                    if (channel.live != null) {
                        Icon(HxIcons.Play, contentDescription = "Se live", modifier = Modifier.size(16.dp), tint = Homex.TextSecondary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    program?.title ?: "Ingen programinfo",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    channel.live?.let { "Se live i ${it.appName}" } ?: program?.categories?.joinToString(" · ").orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Homex.TextTertiary,
                    maxLines = 1,
                )
            }
            program?.let { ProgressBar(it.progressAt(now), Modifier.align(Alignment.BottomCenter)) }
        }
    }
}

@Composable
private fun NextCard(program: TvProgram, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GuideCard(width = 220, onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(program.start.clock(), style = MaterialTheme.typography.labelLarge, color = Homex.TextSecondary)
                if (program.premiere) {
                    Spacer(Modifier.width(8.dp))
                    HxBadge("PREMIERE")
                } else if (program.live) {
                    Spacer(Modifier.width(8.dp))
                    LiveBadge()
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(program.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DayCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GuideCard(width = 150, onClick = onClick, modifier = modifier) {
        Column(Modifier.fillMaxHeight().padding(14.dp), verticalArrangement = Arrangement.Center) {
            Text("Hele dagen", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("og de næste dage ›", style = MaterialTheme.typography.labelMedium, color = Homex.TextTertiary)
        }
    }
}

@Composable
internal fun LiveBadge() {
    Box(
        Modifier
            .background(Homex.Live, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text("LIVE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
    }
}
