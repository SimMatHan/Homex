package dk.simon.plexhome.ui.guide

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.tvguide.ProgramDetails
import dk.simon.plexhome.tvguide.TvChannel
import dk.simon.plexhome.tvguide.TvProgram
import dk.simon.plexhome.ui.components.HxBadge
import dk.simon.plexhome.ui.components.HxButton
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.ProgressBar
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.ignoreHeldSelectKey
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.theme.Homex
import kotlinx.coroutines.delay
import java.time.Instant

/** One channel's day as a timeline: past dimmed, the current programme marked, next days as chips. */
@Composable
fun ChannelDayScreen(viewModel: ChannelDayViewModel, onWatchLive: (TvChannel) -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var detailsFor by remember { mutableStateOf<TvProgram?>(null) }
    val listState = rememberLazyListState()
    val currentRequester = remember { FocusRequester() }
    val watchRequester = remember { FocusRequester() }

    // Today: scroll to and focus the programme that is on now.
    LaunchedEffect(state.programs, state.date) {
        if (state.programs.isEmpty()) return@LaunchedEffect
        val index = state.programs.indexOfFirst { it.isOnAt(state.now) }
        listState.scrollToItem((index - 1).coerceAtLeast(0))
        repeat(10) {
            delay(32)
            if ((index >= 0 && currentRequester.tryRequestFocus()) || (index < 0 && watchRequester.tryRequestFocus())) return@LaunchedEffect
        }
    }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(start = 64.dp, top = 36.dp, end = 64.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    state.channel?.let { ChannelLogo(it, Modifier.width(120.dp), height = 60) }
                    Spacer(Modifier.width(20.dp))
                    Text(state.channel?.name.orEmpty(), style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.width(28.dp))
                    state.channel?.let { channel ->
                        HxButton(
                            channel.live?.let { "Se live i ${it.appName}" } ?: "Kan ikke ses live her",
                            onClick = { onWatchLive(channel) },
                            icon = HxIcons.Play,
                            primary = true,
                            enabled = channel.live != null,
                            modifier = Modifier.focusRequester(watchRequester),
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                    items(state.dates) { date ->
                        DateChip(date.chipLabel(state.dates.first()), selected = date == state.date, onClick = { viewModel.select(date) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                when {
                    state.loading -> Text("Henter program …", color = Homex.TextTertiary)
                    state.error != null -> Text(state.error.orEmpty(), color = Homex.TextSecondary)
                    state.programs.isEmpty() -> Text("Intet program for denne dag.", color = Homex.TextSecondary)
                    else -> LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 4.dp, bottom = 64.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(state.programs, key = { _, p -> p.id + p.start }) { _, program ->
                            val current = program.isOnAt(state.now)
                            TimelineRow(
                                program = program,
                                now = state.now,
                                onClick = { detailsFor = program },
                                modifier = if (current) Modifier.focusRequester(currentRequester) else Modifier,
                            )
                        }
                    }
                }
            }
            val channel = state.channel
            detailsFor?.let { program ->
                if (channel != null) {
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
    BackHandler(enabled = detailsFor == null, onBack = onBack)
}

@Composable
private fun DateChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Surface(
        onClick = onClick,
        modifier = Modifier.height(40.dp).focusOnHover(),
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
                .then(if (selected) Modifier.background(Homex.BrandGradient, shape) else Modifier.background(Color.White.copy(alpha = 0.10f), shape))
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun TimelineRow(program: TvProgram, now: Instant, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val current = program.isOnAt(now)
    val past = program.hasEndedAt(now)
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(0.82f).height(68.dp).alpha(if (past) 0.5f else 1f).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            border = if (current) Border(BorderStroke(1.dp, Homex.Violet.copy(alpha = 0.7f)), shape = shape) else Border.None,
            focusedBorder = Border(BorderStroke(3.dp, Homex.Focus), shape = shape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (current) Homex.SurfaceRaised else Color.White.copy(alpha = 0.04f),
            contentColor = Homex.TextPrimary,
            focusedContainerColor = Homex.SurfaceRaised,
            focusedContentColor = Homex.TextPrimary,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(program.start.clock(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(72.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(program.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (current) {
                            Spacer(Modifier.width(10.dp))
                            HxBadge("NU", highlight = true)
                        }
                        if (program.live) {
                            Spacer(Modifier.width(6.dp))
                            LiveBadge()
                        }
                        if (program.premiere) {
                            Spacer(Modifier.width(6.dp))
                            HxBadge("PREMIERE")
                        }
                    }
                    val meta = listOfNotNull(
                        program.categories.joinToString(" · ").takeIf { it.isNotBlank() },
                        "Genudsendelse".takeIf { program.rerun },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelMedium, color = Homex.TextTertiary, maxLines = 1)
                }
                Text(program.end.clock(), style = MaterialTheme.typography.labelLarge, color = Homex.TextTertiary)
            }
            if (current) ProgressBar(program.progressAt(now), Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Programme details: picture, times, description; "Se live" while it is on. */
@Composable
fun ProgramDialog(
    channel: TvChannel,
    program: TvProgram,
    now: Instant,
    loadDetails: suspend (TvProgram) -> ProgramDetails?,
    onWatchLive: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val details by produceState<ProgramDetails?>(null, program) { value = loadDetails(program) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(10) {
            delay(16)
            if (first.tryRequestFocus()) return@LaunchedEffect
        }
    }
    val onNow = program.isOnAt(now)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .width(760.dp)
                .background(Homex.Surface, RoundedCornerShape(16.dp))
                .padding(28.dp)
                .ignoreHeldSelectKey()
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup(),
        ) {
            details?.imageUrl?.let { url ->
                AsyncImage(
                    url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(260.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(24.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(program.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    listOfNotNull(
                        channel.name,
                        program.span(),
                        details?.episode,
                        details?.year?.toString(),
                        program.categories.firstOrNull(),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.titleSmall,
                    color = Homex.TextSecondary,
                )
                details?.originalTitle?.let {
                    Text("Originaltitel: $it", style = MaterialTheme.typography.labelMedium, color = Homex.TextTertiary)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    details?.description ?: if (details == null) "Henter beskrivelse …" else "Ingen beskrivelse.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Homex.TextPrimary,
                    maxLines = 7,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (onNow && channel.live != null) {
                        HxButton(
                            "Se live i ${channel.live.appName}",
                            onClick = {
                                onDismiss()
                                onWatchLive()
                            },
                            icon = HxIcons.Play,
                            primary = true,
                            modifier = Modifier.focusRequester(first),
                        )
                        HxButton("Luk", onClick = onDismiss)
                    } else {
                        HxButton("Luk", onClick = onDismiss, modifier = Modifier.focusRequester(first))
                    }
                }
            }
        }
    }
}
