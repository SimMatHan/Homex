package dk.simon.plexhome.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.ui.components.ArtworkBackdrop
import dk.simon.plexhome.ui.components.LandscapeCard
import dk.simon.plexhome.ui.components.PosterCard
import dk.simon.plexhome.ui.components.RecommendationCard
import dk.simon.plexhome.ui.components.SkeletonCard
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.components.formatRemaining
import dk.simon.plexhome.ui.components.metaLine
import kotlinx.coroutines.delay

private val ScreenPadding = 48.dp

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    imageUrls: ImageUrls,
    serverName: String,
    onOpenItem: (MediaItem) -> Unit,
    onOpenDebug: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Coming back from the Plex app: watch progress has changed, so refresh "continue watching".
    LifecycleResumeEffect(Unit) {
        viewModel.onResumed()
        onPauseOrDispose { }
    }

    // The hero follows focus, but only after focus rests briefly, so fast scrolling stays smooth.
    var focused by remember { mutableStateOf<MediaItem?>(null) }
    var focusedRowId by remember { mutableStateOf(viewModel.lastFocused?.rowId) }
    var hero by remember { mutableStateOf<MediaItem?>(null) }

    // Full hero only while focus is in the first row; further down it shrinks to title + facts
    // so the rows get (almost) the whole screen.
    val firstRowId = state.rows.firstOrNull { (it.content as? RowContent.Loaded)?.items?.isNotEmpty() == true }?.id
    val heroExpanded = focusedRowId == null || focusedRowId == firstRowId
    LaunchedEffect(focused) {
        delay(180)
        if (focused != null) hero = focused
    }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        val error = state.error
        if (error != null) {
            HomeError(error, onRetry = viewModel::retry, onOpenDebug = onOpenDebug)
            return@Surface
        }
        Box(Modifier.fillMaxSize()) {
            ArtworkBackdrop(imageUrls.backdrop(hero?.backdropPath))
            Column(Modifier.fillMaxSize()) {
                TopBar(serverName, onOpenSettings, onOpenDebug, onLogout)
                HeroInfo(hero, expanded = heroExpanded)
                HomeRows(
                    rows = state.rows,
                    imageUrls = imageUrls,
                    restoreTarget = viewModel.lastFocused,
                    onOpenItem = onOpenItem,
                    onFocusItem = { rowId, item ->
                        focused = item
                        focusedRowId = rowId
                        viewModel.lastFocused = FocusTarget(rowId, item.ratingKey)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TopBar(serverName: String, onOpenSettings: () -> Unit, onOpenDebug: () -> Unit, onLogout: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenPadding, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Plex Home", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(serverName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.focusOnHover()) { Text("Indstillinger") }
        Spacer(Modifier.width(12.dp))
        OutlinedButton(onClick = onOpenDebug, modifier = Modifier.focusOnHover()) { Text("Debug") }
        Spacer(Modifier.width(12.dp))
        // Two-step logout: the first press only arms the button for a few seconds.
        var armed by remember { mutableStateOf(false) }
        LaunchedEffect(armed) {
            if (armed) {
                delay(4_000)
                armed = false
            }
        }
        OutlinedButton(
            onClick = { if (armed) onLogout() else armed = true },
            modifier = Modifier.focusOnHover(),
        ) { Text(if (armed) "Tryk igen for at logge ud" else "Log ud") }
    }
}

@Composable
private fun HeroInfo(item: MediaItem?, expanded: Boolean) {
    val height by animateDpAsState(if (expanded) 168.dp else 64.dp, tween(200), label = "hero-height")
    // Fixed height and clipped, so long titles/summaries can never spill into the rows below.
    Box(
        Modifier
            .fillMaxWidth(0.55f)
            .height(height)
            .clipToBounds()
            .padding(horizontal = ScreenPadding),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (item != null) HeroText(item, expanded)
    }
}

@Composable
private fun HeroText(item: MediaItem, expanded: Boolean) {
    Column {
        Text(
            item.title,
            style = MaterialTheme.typography.headlineLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (expanded) {
            item.episodeTitle?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(4.dp))
        val meta = listOfNotNull(metaLine(item).takeIf { it.isNotBlank() }, formatRemaining(item)).joinToString("  ·  ")
        Text(
            meta,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (expanded) {
            item.summary?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun HomeRows(
    rows: List<HomeRow>,
    imageUrls: ImageUrls,
    restoreTarget: FocusTarget?,
    onOpenItem: (MediaItem) -> Unit,
    onFocusItem: (rowId: String, item: MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Focus goes to the card focused last (coming back from a detail page) or else to the
    // first card, once that card exists. Retried for a few frames while lazy lists lay out.
    val target = restoreTarget ?: rows.firstNotNullOfOrNull { row ->
        (row.content as? RowContent.Loaded)?.items?.firstOrNull()?.let { FocusTarget(row.id, it.ratingKey) }
    }
    val requester = remember { FocusRequester() }
    var focusPlaced by remember { mutableStateOf(false) }
    LaunchedEffect(target) {
        if (target == null || focusPlaced) return@LaunchedEffect
        repeat(20) {
            delay(32)
            if (requester.tryRequestFocus()) {
                focusPlaced = true
                return@LaunchedEffect
            }
        }
    }

    val defaultSpec = LocalBringIntoViewSpec.current
    val rowTitlePx = with(LocalDensity.current) { RowTitleHeight.toPx() }
    val focusedRowOnTop = remember(rowTitlePx) { focusedRowOnTop(rowTitlePx) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides focusedRowOnTop) {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(top = 4.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(rows, key = { it.id }) { row ->
                Column {
                    Text(
                        row.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = ScreenPadding, top = 4.dp),
                    )
                    // Horizontal rows keep the platform's default scrolling.
                    CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                        RowBody(
                            row = row,
                            imageUrls = imageUrls,
                            onOpenItem = onOpenItem,
                            onFocusItem = { onFocusItem(row.id, it) },
                            focusKey = target?.takeIf { it.rowId == row.id }?.ratingKey,
                            requester = requester,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowBody(
    row: HomeRow,
    imageUrls: ImageUrls,
    onOpenItem: (MediaItem) -> Unit,
    onFocusItem: (MediaItem) -> Unit,
    focusKey: String?,
    requester: FocusRequester,
) {
    val landscape = row.kind == RowKind.CONTINUE_WATCHING
    val rowPadding = PaddingValues(horizontal = ScreenPadding, vertical = 12.dp)
    when (val content = row.content) {
        RowContent.Loading -> LazyRow(
            contentPadding = rowPadding,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            userScrollEnabled = false,
        ) {
            items(8) { SkeletonCard(landscape) }
        }

        RowContent.Failed -> RowMessage("Kunne ikke hente denne række.")
        is RowContent.Placeholder -> RowMessage(content.message)
        is RowContent.Recommended -> LazyRow(
            modifier = Modifier.focusRestorer(),
            contentPadding = rowPadding,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(content.recommendations, key = { it.item.ratingKey }) { rec ->
                RecommendationCard(
                    item = rec.item,
                    reason = rec.reason,
                    imageUrl = imageUrls.poster(rec.item.posterPath),
                    onClick = { onOpenItem(rec.item) },
                    onFocused = { onFocusItem(rec.item) },
                )
            }
        }
        is RowContent.Loaded -> if (content.items.isEmpty()) {
            RowMessage("Ingenting her endnu.")
        } else {
            // Start scrolled to the card that should get focus (it may be far into the row).
            val startIndex = focusKey?.let { key -> content.items.indexOfFirst { it.ratingKey == key } }?.coerceAtLeast(0) ?: 0
            LazyRow(
                state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex),
                // Moving back into a row puts focus on the card you left, not the first one.
                modifier = Modifier.focusRestorer(),
                contentPadding = rowPadding,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(content.items, key = { it.ratingKey }) { item ->
                    val cardModifier = if (item.ratingKey == focusKey) Modifier.focusRequester(requester) else Modifier
                    if (landscape) {
                        LandscapeCard(
                            item = item,
                            imageUrl = imageUrls.landscape(item.landscapePath),
                            onClick = { onOpenItem(item) },
                            onFocused = { onFocusItem(item) },
                            modifier = cardModifier,
                        )
                    } else {
                        PosterCard(
                            item = item,
                            imageUrl = imageUrls.poster(item.posterPath),
                            onClick = { onOpenItem(item) },
                            onFocused = { onFocusItem(item) },
                            modifier = cardModifier,
                        )
                    }
                }
            }
        }
    }
}

/** Row title + padding above the cards. */
private val RowTitleHeight = 40.dp

/**
 * Vertical scrolling that always puts the focused row (its title, just above the focused card)
 * at the top of the list area, so a half-visible row never hangs under the hero.
 * Compose's TV default instead pivots the focused card to ~30 % of the height.
 */
@OptIn(ExperimentalFoundationApi::class)
private fun focusedRowOnTop(rowTitlePx: Float) = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - rowTitlePx
}

@Composable
private fun RowMessage(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 16.dp),
    )
}

@Composable
private fun HomeError(message: String, onRetry: () -> Unit, onOpenDebug: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Serveren svarer ikke", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        Text(message, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(focus)) { Text("Prøv igen") }
            OutlinedButton(onClick = onOpenDebug) { Text("Debug") }
        }
    }
}
