package dk.simon.plexhome.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.ui.components.ArtworkBackdrop
import dk.simon.plexhome.ui.components.HeroText
import dk.simon.plexhome.ui.components.HxButton
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.LandscapeCard
import dk.simon.plexhome.ui.components.PosterCard
import dk.simon.plexhome.ui.components.RowBleed
import dk.simon.plexhome.ui.components.bleedStart
import dk.simon.plexhome.ui.components.ServiceTag
import dk.simon.plexhome.ui.components.SpotlightCard
import dk.simon.plexhome.ui.components.serviceColor
import dk.simon.plexhome.ui.components.HxBadge
import dk.simon.plexhome.ui.components.rememberImagePrefetcher
import dk.simon.plexhome.ui.components.RecommendationCard
import dk.simon.plexhome.ui.components.SkeletonCard
import dk.simon.plexhome.ui.components.Top10Card
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.shell.RailCollapsedWidth
import dk.simon.plexhome.ui.theme.Homex
import dk.simon.plexhome.ui.theme.RowTitleStyle
import kotlinx.coroutines.delay

/** Left edge of content, right of the collapsed menu. */
val ContentStart = RailCollapsedWidth + 48.dp

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    imageUrls: ImageUrls,
    onOpenItem: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Coming back from playback: watch progress has changed, so refresh "continue watching".
    LifecycleResumeEffect(Unit) {
        viewModel.onResumed()
        onPauseOrDispose { }
    }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        val error = state.error
        if (error != null) {
            HomeError(error, onRetry = viewModel::retry, onOpenSettings = onOpenSettings)
            return@Surface
        }
        var actionsFor by remember { mutableStateOf<MediaItem?>(null) }
        val continueRow = remember { FocusRequester() }
        var refocusContinue by remember { mutableIntStateOf(0) }
        // After the menu closes, focus goes back to the "Fortsæt med at se" row (the card that was
        // removed is gone, so the row's focus restorer picks its neighbour).
        LaunchedEffect(refocusContinue) {
            if (refocusContinue == 0) return@LaunchedEffect
            repeat(10) {
                delay(32)
                if (continueRow.tryRequestFocus()) return@LaunchedEffect
            }
        }
        Box(Modifier.fillMaxSize()) {
            BrowseLayout(
                rows = state.rows,
                featured = state.featured,
                imageUrls = imageUrls,
                restoreTarget = viewModel.lastFocused,
                onRememberFocus = { viewModel.lastFocused = it },
                onOpenItem = onOpenItem,
                onPlay = onPlay,
                continueActions = ContinueRowActions(onLongPress = { actionsFor = it }, rowRequester = continueRow),
            )
            NoticeToast(
                state.notice,
                onShown = viewModel::clearNotice,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp),
            )
            actionsFor?.let { item ->
                ItemActionsDialog(
                    item = item,
                    actions = listOf(
                        ItemAction("Fortsæt afspilning", HxIcons.Play) { onPlay(item) },
                        ItemAction("Fjern fra Fortsæt med at se", HxIcons.Remove) { viewModel.removeFromContinueWatching(item) },
                        ItemAction("Markér som set", HxIcons.Check) { viewModel.markWatched(item) },
                        ItemAction(if (item.type == MediaType.EPISODE) "Gå til serien" else "Mere info", HxIcons.Info) { onOpenItem(item) },
                    ),
                    onDismiss = {
                        actionsFor = null
                        refocusContinue++
                    },
                )
            }
        }
    }
}

/** Long-press support for the "Fortsæt med at se" row. */
class ContinueRowActions(val onLongPress: (MediaItem) -> Unit, val rowRequester: FocusRequester)

/**
 * Netflix/Viaplay-style page: full-bleed artwork, a billboard with buttons on top, rows below.
 * While focus is in the rows the top area describes the focused card instead.
 * Shared by Hjem, Film and Serier.
 */
@Composable
fun BrowseLayout(
    rows: List<HomeRow>,
    featured: List<MediaItem>,
    imageUrls: ImageUrls,
    restoreTarget: FocusTarget?,
    onRememberFocus: (FocusTarget?) -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    continueActions: ContinueRowActions? = null,
) {
    var focusedCard by remember { mutableStateOf<MediaItem?>(null) }
    var focusedRowId by remember { mutableStateOf(restoreTarget?.rowId) }
    var heroItem by remember { mutableStateOf<MediaItem?>(null) }
    var featuredIndex by remember { mutableIntStateOf(0) }
    var billboardFocused by remember { mutableStateOf(false) }

    val inBillboard = focusedRowId == null
    val billboardItem = featured.getOrNull(featuredIndex % featured.size.coerceAtLeast(1))

    // Billboard rotates through the featured titles while it has focus and the user is idle.
    LaunchedEffect(billboardFocused, featured.size, featuredIndex) {
        if (billboardFocused && featured.size > 1) {
            delay(9_000)
            featuredIndex = (featuredIndex + 1) % featured.size
        }
    }
    // The hero follows the focused card once focus rests, so fast scrolling stays smooth.
    LaunchedEffect(focusedCard, inBillboard, billboardItem) {
        if (inBillboard) {
            heroItem = billboardItem
        } else if (focusedCard != null) {
            delay(180)
            heroItem = focusedCard
        }
    }

    Box(Modifier.fillMaxSize()) {
        ArtworkBackdrop(imageUrls.backdrop(heroItem?.backdropPath), widthFraction = 0.7f, heightFraction = 0.75f)
        Column(Modifier.fillMaxSize().padding(start = ContentStart)) {
            val heroHeight by animateDpAsState(if (inBillboard) 330.dp else 196.dp, tween(220), label = "hero")
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(heroHeight)
                    .clipToBounds()
                    // Room for focused buttons to zoom without being clipped at the left edge.
                    .padding(top = 36.dp, start = 8.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                val item = heroItem
                if (item != null) {
                    if (inBillboard) {
                        Billboard(
                            item = item,
                            imageUrls = imageUrls,
                            count = featured.size,
                            index = featuredIndex % featured.size.coerceAtLeast(1),
                            onPlay = { onPlay(item) },
                            onInfo = { onOpenItem(item) },
                            onFocusChanged = { billboardFocused = it },
                            autoFocus = restoreTarget == null,
                        )
                    } else {
                        // No cross-fade here: two text layouts per frame while scrolling cost too much.
                        HeroText(item, imageUrls, compact = true, modifier = Modifier.padding(bottom = 12.dp))
                    }
                }
            }
            RowsList(
                rows = rows,
                imageUrls = imageUrls,
                restoreTarget = restoreTarget,
                onOpenItem = onOpenItem,
                onFocusItem = { rowId, item ->
                    focusedCard = item
                    focusedRowId = rowId
                    onRememberFocus(FocusTarget(rowId, item.ratingKey))
                },
                onFocusLeftRows = {
                    focusedRowId = null
                    onRememberFocus(null)
                },
                continueActions = continueActions,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Billboard(
    item: MediaItem,
    imageUrls: ImageUrls,
    count: Int,
    index: Int,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    autoFocus: Boolean,
) {
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (autoFocus) repeat(15) { if (playFocus.tryRequestFocus()) return@LaunchedEffect else delay(40) }
    }
    Column(Modifier.onFocusChanged { onFocusChanged(it.hasFocus) }.padding(bottom = 16.dp)) {
        AnimatedContent(item, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) }, label = "billboard") {
            HeroText(it, imageUrls, compact = false)
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val resume = (item.viewOffsetMillis ?: 0) > 0
            HxButton(
                if (resume) "Fortsæt" else "Afspil",
                onClick = onPlay,
                icon = HxIcons.Play,
                primary = true,
                modifier = Modifier.focusRequester(playFocus),
            )
            Spacer(Modifier.width(14.dp))
            HxButton("Mere info", onClick = onInfo, icon = HxIcons.Info)
            if (count > 1) {
                Spacer(Modifier.width(28.dp))
                repeat(count) { i ->
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (i == index) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (i == index) Homex.TextPrimary else Homex.TextTertiary),
                    )
                }
            }
        }
    }
}

/** Row title + padding above the cards. */
private val RowTitleHeight = 40.dp

/** Vertical scrolling that puts the focused row (its title) at the top of the rows area. */
@OptIn(ExperimentalFoundationApi::class)
private fun focusedRowOnTop(rowTitlePx: Float) = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - rowTitlePx
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowsList(
    rows: List<HomeRow>,
    imageUrls: ImageUrls,
    restoreTarget: FocusTarget?,
    onOpenItem: (MediaItem) -> Unit,
    onFocusItem: (rowId: String, item: MediaItem) -> Unit,
    onFocusLeftRows: () -> Unit,
    modifier: Modifier = Modifier,
    continueActions: ContinueRowActions? = null,
) {
    // Coming back from a detail page: focus the card that had focus before.
    val requester = remember { FocusRequester() }
    var focusPlaced by remember { mutableStateOf(false) }
    LaunchedEffect(restoreTarget, rows.size) {
        if (restoreTarget == null || focusPlaced) return@LaunchedEffect
        repeat(20) {
            delay(32)
            if (requester.tryRequestFocus()) {
                focusPlaced = true
                return@LaunchedEffect
            }
        }
    }

    // Artwork for the next two rows, and the hero images of the neighbouring cards.
    val prefetcher = rememberImagePrefetcher()
    fun prefetchAround(rows: List<HomeRow>, rowId: String, item: MediaItem) {
        val index = rows.indexOfFirst { it.id == rowId }
        if (index < 0) return
        rows.drop(index + 1).take(2).forEach { prefetcher.prefetch(it.cardImageUrls(imageUrls).take(10)) }
        val items = rows[index].items()
        val at = items.indexOfFirst { it.ratingKey == item.ratingKey }
        if (at >= 0) {
            items.subList(at, (at + 3).coerceAtMost(items.size)).forEach {
                prefetcher.prefetch(listOf(imageUrls.backdrop(it.backdropPath), imageUrls.logo(it.logoPath)))
            }
        }
        prefetcher.prefetch(rows[index].cardImageUrls(imageUrls).drop(at.coerceAtLeast(0)).take(12))
    }

    val defaultSpec = LocalBringIntoViewSpec.current
    val rowTitlePx = with(LocalDensity.current) { RowTitleHeight.toPx() }
    val spec = remember(rowTitlePx) { focusedRowOnTop(rowTitlePx) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyColumn(
            modifier = modifier.onFocusChanged { if (!it.hasFocus) onFocusLeftRows() },
            contentPadding = PaddingValues(top = 4.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(rows, key = { it.id }) { row ->
                Column {
                    RowHeader(row, Modifier.padding(top = 6.dp))
                    CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                        RowBody(
                            row = row,
                            imageUrls = imageUrls,
                            onOpenItem = onOpenItem,
                            onFocusItem = {
                                onFocusItem(row.id, it)
                                prefetchAround(rows, row.id, it)
                            },
                            focusKey = restoreTarget?.takeIf { it.rowId == row.id }?.ratingKey,
                            requester = requester,
                            continueActions = continueActions.takeIf { row.kind == RowKind.CONTINUE_WATCHING },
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
    continueActions: ContinueRowActions? = null,
) {
    val landscape = row.kind == RowKind.CONTINUE_WATCHING
    // Small left padding lets the first card zoom without being clipped.
    val rowPadding = PaddingValues(start = RowBleed + 2.dp, end = 64.dp, top = 14.dp, bottom = 14.dp)
    fun mod(key: String) = if (key == focusKey) Modifier.focusRequester(requester) else Modifier

    when (val content = row.content) {
        RowContent.Loading -> LazyRow(modifier = Modifier.bleedStart(), contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(14.dp), userScrollEnabled = false) {
            items(8) { SkeletonCard(landscape) }
        }
        RowContent.Failed -> RowMessage("Kunne ikke hente denne række.")
        is RowContent.Placeholder -> RowMessage(content.message)
        is RowContent.Ranked -> LazyRow(
            modifier = Modifier.bleedStart().focusRestorer(),
            contentPadding = rowPadding,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(content.entries, key = { it.second.ratingKey }) { (rank, item) ->
                Top10Card(rank, item, imageUrls.poster(item.posterPath), { onOpenItem(item) }, { onFocusItem(item) }, mod(item.ratingKey))
            }
        }
        is RowContent.Recommended -> if (row.kind == RowKind.FOR_YOU) {
            LazyRow(
                modifier = Modifier.bleedStart().focusRestorer(),
                contentPadding = rowPadding,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(content.recommendations, key = { it.item.ratingKey }) { rec ->
                    SpotlightCard(
                        rec = rec,
                        imageUrls = imageUrls,
                        onClick = { onOpenItem(rec.item) },
                        onFocused = { onFocusItem(rec.item) },
                        modifier = mod(rec.item.ratingKey),
                    )
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.bleedStart().focusRestorer(),
                contentPadding = rowPadding,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(content.recommendations, key = { it.item.ratingKey }) { rec ->
                    RecommendationCard(
                        item = rec.item,
                        reason = rec.reason,
                        // Service shelves carry the service in their heading; only Top 10 ranks on the poster.
                        badge = if (row.kind == RowKind.SERVICE) rec.top10Rank?.let { "TOP $it" } else rec.badge,
                        imageUrl = imageUrls.poster(rec.item.posterPath),
                        onClick = { onOpenItem(rec.item) },
                        onFocused = { onFocusItem(rec.item) },
                        modifier = mod(rec.item.ratingKey),
                        match = rec.match,
                    )
                }
            }
        }
        is RowContent.Loaded -> if (content.items.isEmpty()) {
            RowMessage("Ingenting her endnu.")
        } else {
            val startIndex = focusKey?.let { key -> content.items.indexOfFirst { it.ratingKey == key } }?.coerceAtLeast(0) ?: 0
            LazyRow(
                state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex),
                modifier = Modifier.bleedStart().then(continueActions?.let { Modifier.focusRequester(it.rowRequester) } ?: Modifier).focusRestorer(),
                contentPadding = rowPadding,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(content.items, key = { _, it -> it.ratingKey }) { _, item ->
                    if (landscape) {
                        LandscapeCard(
                            item, imageUrls.landscape(item.landscapePath), { onOpenItem(item) }, { onFocusItem(item) }, mod(item.ratingKey),
                            onLongClick = continueActions?.let { actions -> { actions.onLongPress(item) } },
                        )
                    } else {
                        PosterCard(item, imageUrls.poster(item.posterPath), { onOpenItem(item) }, { onFocusItem(item) }, mod(item.ratingKey))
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
        color = Homex.TextTertiary,
        modifier = Modifier.padding(vertical = 16.dp),
    )
}

@Composable
private fun HomeError(message: String, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    Column(
        Modifier.fillMaxSize().padding(start = ContentStart),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Serveren svarer ikke", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        Text(message, style = MaterialTheme.typography.titleLarge, color = Homex.TextSecondary)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HxButton("Prøv igen", onClick = onRetry, primary = true, modifier = Modifier.focusRequester(focus))
            HxButton("Indstillinger", onClick = onOpenSettings)
        }
    }
}

/** The items of a row, whatever kind of content it holds. */
internal fun HomeRow.items(): List<MediaItem> = when (val c = content) {
    is RowContent.Loaded -> c.items
    is RowContent.Recommended -> c.recommendations.map { it.item }
    is RowContent.Ranked -> c.entries.map { it.second }
    else -> emptyList()
}

/** The card artwork URLs of a row, in order (same URLs the cards request). */
internal fun HomeRow.cardImageUrls(imageUrls: ImageUrls): List<String?> = when (kind) {
    RowKind.CONTINUE_WATCHING -> items().map { imageUrls.landscape(it.landscapePath) }
    RowKind.FOR_YOU -> items().flatMap { listOf(imageUrls.spotlight(it.backdropPath ?: it.landscapePath), imageUrls.logo(it.logoPath)) }
    else -> items().map { imageUrls.poster(it.posterPath) }
}

/**
 * Row heading. Service shelves get the service's coloured tag in front ("[HBO MAX] Det bedste –
 * klar hos dig"); "Udvalgt til dig" gets the brand gradient tag. Same height as a plain title,
 * which the focused-row scrolling relies on.
 */
@Composable
private fun RowHeader(row: HomeRow, modifier: Modifier = Modifier) {
    when {
        row.kind == RowKind.SERVICE && row.service != null -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            ServiceTag(row.service.label, serviceColor(row.service), large = true)
            Spacer(Modifier.width(12.dp))
            Text("Det bedste – klar hos dig", style = RowTitleStyle)
        }
        row.kind == RowKind.FOR_YOU -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(row.title, style = RowTitleStyle)
            Spacer(Modifier.width(12.dp))
            HxBadge("PERSONLIGT", highlight = true)
        }
        row.kind == RowKind.CONTINUE_WATCHING -> Row(modifier, verticalAlignment = Alignment.Bottom) {
            Text(row.title, style = RowTitleStyle)
            Spacer(Modifier.width(14.dp))
            Text(
                "Hold OK nede for flere valg",
                style = MaterialTheme.typography.labelMedium,
                color = Homex.TextTertiary,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        else -> Text(row.title, style = RowTitleStyle, modifier = modifier)
    }
}
