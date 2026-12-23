package dk.simon.plexhome.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.domain.Season
import dk.simon.plexhome.ui.components.ArtworkBackdrop
import dk.simon.plexhome.ui.components.HxButton
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.HxMetaRow
import dk.simon.plexhome.ui.components.TitleLogo
import dk.simon.plexhome.ui.components.metaParts
import dk.simon.plexhome.ui.theme.Homex
import androidx.compose.ui.graphics.Brush
import dk.simon.plexhome.ui.components.ProgressBar
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.tryRequestFocus
import kotlinx.coroutines.launch
import dk.simon.plexhome.ui.components.formatDuration
import dk.simon.plexhome.ui.components.formatRemaining
import dk.simon.plexhome.ui.components.metaLine

private val Padding = 72.dp

/**
 * Compose's TV default pivots the focused element to ~30 % of the screen. On the detail page that
 * hides the title, so here we only scroll when the focused element would otherwise be off-screen.
 */
@OptIn(ExperimentalFoundationApi::class)
private val MinimalScrollSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val trailing = offset + size
        return when {
            offset >= 0f && trailing <= containerSize -> 0f
            offset < 0f || size > containerSize -> offset
            else -> trailing - containerSize
        }
    }
}

@Composable
fun DetailScreen(
    viewModel: DetailViewModel,
    imageUrls: ImageUrls,
    onPlay: (item: MediaItem, fromStart: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val item = state.item
    LifecycleResumeEffect(Unit) {
        viewModel.onResumed()
        onPauseOrDispose { }
    }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        when {
            state.loading -> CenterText("Henter …")
            item == null -> DetailError(state.error ?: "Ukendt fejl", viewModel::retry, onBack)
            else -> Box(Modifier.fillMaxSize()) {
                ArtworkBackdrop(imageUrls.backdrop(item.backdropPath), widthFraction = 0.82f, heightFraction = 0.92f)
                DetailContent(state, item, imageUrls, onPlay, viewModel::selectSeason)
            }
        }
    }
}

@Composable
private fun DetailContent(
    state: DetailUiState,
    item: MediaItem,
    imageUrls: ImageUrls,
    onPlay: (MediaItem, Boolean) -> Unit,
    onSelectSeason: (Season) -> Unit,
) {
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(item.ratingKey) { playFocus.tryRequestFocus() }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    CompositionLocalProvider(LocalBringIntoViewSpec provides MinimalScrollSpec) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 48.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
            Header(
                item = item,
                nextEpisode = state.nextEpisode,
                imageUrls = imageUrls,
                playFocus = playFocus,
                onPlay = onPlay,
                // The header text is not focusable, so moving up only reaches the buttons.
                // Scroll all the way up whenever focus enters the header so the title shows again.
                modifier = Modifier.onFocusChanged {
                    if (it.hasFocus) scope.launch { listState.animateScrollToItem(0) }
                },
            )
        }

            if (item.type == MediaType.SHOW && state.seasons.isNotEmpty()) {
                item(key = "seasons") {
                    SeasonChips(state.seasons, state.selectedSeason, onSelectSeason)
                }
                if (state.episodesLoading) {
                    item(key = "episodes-loading") {
                        Text("Henter afsnit …", modifier = Modifier.padding(horizontal = Padding), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                items(state.episodes, key = { it.ratingKey }) { episode ->
                    EpisodeRow(
                        episode = episode,
                        imageUrl = imageUrls.landscape(episode.landscapePath),
                        isNext = episode.ratingKey == state.nextEpisode?.ratingKey,
                        onClick = { onPlay(episode, false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(
    item: MediaItem,
    nextEpisode: MediaItem?,
    imageUrls: ImageUrls,
    playFocus: FocusRequester,
    onPlay: (MediaItem, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth(0.58f)
            .padding(horizontal = Padding),
    ) {
        Box(Modifier.height(120.dp), contentAlignment = Alignment.BottomStart) {
            TitleLogo(item, imageUrls, maxHeight = 120.dp)
        }
        item.tagline?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.titleMedium, color = Homex.TextSecondary)
        }
        Spacer(Modifier.height(14.dp))
        HxMetaRow(metaParts(item), rating = item.contentRating, score = item.externalRating, criticScore = item.criticScore)
        item.summary?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, style = MaterialTheme.typography.bodyLarge, color = Homex.TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        val credits = buildList {
            if (item.cast.isNotEmpty()) add("Medvirkende: " + item.cast.joinToString(", "))
            if (item.directors.isNotEmpty()) add("Instruktør: " + item.directors.take(2).joinToString(", "))
        }
        if (credits.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            credits.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Homex.TextTertiary) }
        }
        Spacer(Modifier.height(24.dp))

        // For shows the buttons act on the next episode; for movies/episodes on the item itself.
        val target = if (item.type == MediaType.SHOW) nextEpisode else item
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (target != null) {
                val resume = (target.viewOffsetMillis ?: 0) > 0
                val label = buildString {
                    append(if (resume) "Fortsæt" else "Afspil")
                    target.episodeLabel?.takeIf { item.type == MediaType.SHOW }?.let { append("  $it") }
                }
                HxButton(label, onClick = { onPlay(target, false) }, icon = HxIcons.Play, primary = true, modifier = Modifier.focusRequester(playFocus))
                if (resume) {
                    HxButton("Fra start", onClick = { onPlay(target, true) }, icon = HxIcons.Restart)
                    formatRemaining(target)?.let {
                        Text(it, style = MaterialTheme.typography.titleSmall, color = Homex.TextSecondary)
                    }
                }
            } else if (item.type == MediaType.SHOW) {
                Text("Alle afsnit er set.", style = MaterialTheme.typography.titleMedium, color = Homex.TextSecondary)
            }
        }
        target?.progress?.let { progress ->
            Spacer(Modifier.height(14.dp))
            Box(Modifier.width(260.dp)) { ProgressBar(progress) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SeasonChips(seasons: List<Season>, selected: Season?, onSelect: (Season) -> Unit) {
    LazyRow(
        modifier = Modifier.focusRestorer(),
        contentPadding = PaddingValues(horizontal = Padding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(seasons, key = { it.ratingKey }) { season ->
            val done = season.episodeCount > 0 && season.watchedCount == season.episodeCount
            SeasonTab(season.title + if (done) "  ✓" else "", selected = season == selected, onClick = { onSelect(season) })
        }
    }
}

/** Text tab with a gradient underline for the selected season (white pill when focused). */
@Composable
private fun SeasonTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        modifier = Modifier.focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (selected) Homex.TextPrimary else Homex.TextTertiary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .width(28.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (selected) Homex.BrandGradient else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))),
            )
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: MediaItem,
    imageUrl: String?,
    isNext: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .padding(horizontal = Padding)
            .fillMaxWidth(0.72f)
            .focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isNext) Homex.Violet.copy(alpha = 0.14f) else Color.Transparent,
            focusedContainerColor = Homex.SurfaceRaised,
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isNext) Border(BorderStroke(2.dp, Homex.Violet), shape = shape) else Border.None,
            focusedBorder = Border(BorderStroke(3.dp, Homex.Focus), shape = shape),
        ),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(176.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (imageUrl != null) {
                    AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                episode.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${episode.episodeNumber ?: "?"}. ${episode.episodeTitle ?: ""}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isNext) Tag("Næste")
                    if (episode.isWatched) Tag("✓ Set")
                }
                val meta = listOfNotNull(formatDuration(episode.durationMillis), formatRemaining(episode)).joinToString("  ·  ")
                if (meta.isNotEmpty()) {
                    Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                episode.summary?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Spacer(Modifier.width(10.dp))
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Homex.BrandGradient)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

@Composable
private fun CenterText(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun DetailError(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(focus)) { Text("Prøv igen") }
            OutlinedButton(onClick = onBack) { Text("Tilbage") }
        }
    }
}