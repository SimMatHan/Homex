package dk.simon.plexhome.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.ui.components.LandscapeCard
import dk.simon.plexhome.ui.components.PosterCard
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
    onLogout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // The hero follows focus, but only after focus rests briefly, so fast scrolling stays smooth.
    var focused by remember { mutableStateOf<MediaItem?>(null) }
    var hero by remember { mutableStateOf<MediaItem?>(null) }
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
            HeroBackdrop(imageUrls.backdrop(hero?.backdropPath))
            Column(Modifier.fillMaxSize()) {
                TopBar(serverName, onOpenDebug, onLogout)
                HeroInfo(hero)
                HomeRows(
                    rows = state.rows,
                    imageUrls = imageUrls,
                    restoreTarget = viewModel.lastFocused,
                    onOpenItem = onOpenItem,
                    onFocusItem = { rowId, item ->
                        focused = item
                        viewModel.lastFocused = FocusTarget(rowId, item.ratingKey)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeroBackdrop(url: String?) {
    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = url, label = "hero") { target ->
            if (target != null) {
                AsyncImage(
                    model = target,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopEnd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.75f),
                )
            }
        }
        val bg = MaterialTheme.colorScheme.background
        // Scrims keep text readable on any artwork.
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(0f to bg, 0.45f to bg.copy(alpha = 0.85f), 1f to Color.Transparent)),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to bg.copy(alpha = 0.6f), 0.7f to bg)),
        )
    }
}

@Composable
private fun TopBar(serverName: String, onOpenDebug: () -> Unit, onLogout: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenPadding, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Plex Home", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(serverName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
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
private fun HeroInfo(item: MediaItem?) {
    // Fixed height and clipped, so long titles/summaries can never spill into the rows below.
    Box(
        Modifier
            .fillMaxWidth(0.55f)
            .height(190.dp)
            .clipToBounds()
            .padding(horizontal = ScreenPadding),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (item != null) HeroText(item)
    }
}

@Composable
private fun HeroText(item: MediaItem) {
    Column {
        Text(
            item.title,
            style = MaterialTheme.typography.displaySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        item.episodeTitle?.let {
            Text(it, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp))
        val meta = listOfNotNull(metaLine(item).takeIf { it.isNotBlank() }, formatRemaining(item)).joinToString("  ·  ")
        Text(meta, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        item.summary?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(rows, key = { it.id }) { row ->
            Column {
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = ScreenPadding, top = 4.dp),
                )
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
    val rowPadding = PaddingValues(horizontal = ScreenPadding, vertical = 14.dp)
    when (val content = row.content) {
        RowContent.Loading -> LazyRow(
            contentPadding = rowPadding,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            userScrollEnabled = false,
        ) {
            items(8) { SkeletonCard(landscape) }
        }

        RowContent.Failed -> RowMessage("Kunne ikke hente denne række.")
        is RowContent.Placeholder -> RowMessage(content.message)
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
                horizontalArrangement = Arrangement.spacedBy(20.dp),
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
