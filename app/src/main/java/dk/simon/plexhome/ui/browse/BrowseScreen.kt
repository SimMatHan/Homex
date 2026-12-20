package dk.simon.plexhome.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.data.pms.BrowseQuery
import dk.simon.plexhome.data.pms.BrowseRepository
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.data.pms.SortOption
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.ui.components.HxButton
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.PosterCard
import dk.simon.plexhome.ui.components.SkeletonCard
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.RowBleed
import dk.simon.plexhome.ui.components.bleedStart
import dk.simon.plexhome.ui.components.rememberImagePrefetcher
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.home.ContentStart
import dk.simon.plexhome.ui.theme.Homex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import java.text.NumberFormat
import java.util.Locale

private enum class Picker { LIBRARY, GENRE, DECADE, SORT }

private data class Choice(val label: String, val selected: Boolean, val onPick: () -> Unit)

private val ChipShape = RoundedCornerShape(50)
private const val GridColumns = 7
private val Danish: Locale = Locale.forLanguageTag("da-DK")

/** "Film" / "Serier": filter bar on top, paged poster grid below, choices in a side panel. */
@Composable
fun BrowseScreen(viewModel: BrowseViewModel, imageUrls: ImageUrls, onOpenItem: (MediaItem) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query = state.query
    var picker by remember { mutableStateOf<Picker?>(null) }
    val chipRequesters = remember { Picker.entries.associateWith { FocusRequester() } }
    var returnFocusTo by remember { mutableStateOf<Picker?>(null) }

    // Closing the panel puts focus back on the chip that opened it.
    LaunchedEffect(returnFocusTo) {
        val target = returnFocusTo ?: return@LaunchedEffect
        delay(16)
        chipRequesters.getValue(target).tryRequestFocus()
        returnFocusTo = null
    }
    val titleRequester = remember { FocusRequester() }
    val hasFilters = query.isFiltered || query.sort != SortOption.NEWEST || viewModel.titleField.text.isNotEmpty()
    BackHandler(enabled = picker == null && hasFilters) {
        viewModel.clearFilters()
        titleRequester.tryRequestFocus()
    }
    fun closePicker() {
        returnFocusTo = picker
        picker = null
    }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(start = ContentStart, top = 36.dp)) {
                Header(query.type, state.total, state.loading)
                Spacer(Modifier.height(18.dp))
                FilterBar(
                    state = state,
                    titleField = viewModel.titleField,
                    titleRequester = titleRequester,
                    chipRequesters = chipRequesters,
                    onOpen = { picker = it },
                    onToggleUnwatched = viewModel::toggleUnwatched,
                    onClear = viewModel::clearFilters,
                )
                Spacer(Modifier.height(8.dp))
                ResultsGrid(viewModel, state, imageUrls, onOpenItem)
            }
            picker?.let { open ->
                BackHandler { closePicker() }
                ChoicePanel(
                    title = when (open) {
                        Picker.LIBRARY -> "Bibliotek"
                        Picker.GENRE -> "Genre"
                        Picker.DECADE -> "Årti"
                        Picker.SORT -> "Sortér efter"
                    },
                    choices = choicesFor(open, state, viewModel),
                    onDone = ::closePicker,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}

@Composable
private fun Header(type: LibraryType, total: Int?, loading: Boolean) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(if (type == LibraryType.MOVIE) "Film" else "Serier", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.width(18.dp))
        val count = when {
            total != null -> "${NumberFormat.getIntegerInstance(Danish).format(total)} titler"
            loading -> "Henter …"
            else -> null
        }
        if (count != null) {
            Text(count, style = MaterialTheme.typography.titleMedium, color = Homex.TextTertiary, modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}

@Composable
private fun FilterBar(
    state: BrowseUiState,
    titleField: TextFieldState,
    titleRequester: FocusRequester,
    chipRequesters: Map<Picker, FocusRequester>,
    onOpen: (Picker) -> Unit,
    onToggleUnwatched: () -> Unit,
    onClear: () -> Unit,
) {
    val query = state.query
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(end = 48.dp, top = 4.dp, bottom = 4.dp, start = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TitleField(
            titleField,
            if (query.type == LibraryType.MOVIE) "Søg i film" else "Søg i serier",
            Modifier.focusRequester(titleRequester),
        )
        if (state.libraries.size > 1) {
            val label = state.libraries.firstOrNull { it.id == query.libraryId }?.title ?: "Alle biblioteker"
            FilterChip(label, active = false, onClick = { onOpen(Picker.LIBRARY) }, Modifier.focusRequester(chipRequesters.getValue(Picker.LIBRARY)))
        }
        FilterChip(
            query.genre?.label ?: "Genre",
            active = query.genre != null,
            onClick = { onOpen(Picker.GENRE) },
            modifier = Modifier.focusRequester(chipRequesters.getValue(Picker.GENRE)),
        )
        FilterChip(
            query.decade?.let(::decadeLabel) ?: "Årti",
            active = query.decade != null,
            onClick = { onOpen(Picker.DECADE) },
            modifier = Modifier.focusRequester(chipRequesters.getValue(Picker.DECADE)),
        )
        FilterChip(
            query.sort.label,
            active = query.sort != SortOption.NEWEST,
            onClick = { onOpen(Picker.SORT) },
            modifier = Modifier.focusRequester(chipRequesters.getValue(Picker.SORT)),
        )
        FilterChip("Kun usete", active = query.unwatchedOnly, onClick = onToggleUnwatched, toggle = true)
        if (query.isFiltered || query.sort != SortOption.NEWEST) {
            FilterChip("Nulstil", active = false, onClick = onClear, chevron = false)
        }
    }
}

/** Pill button. Active filters get the brand gradient; [toggle] chips show a check instead of a chevron. */
@Composable
private fun FilterChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    toggle: Boolean = false,
    chevron: Boolean = !toggle,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(ChipShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (active) Color.Transparent else Color.White.copy(alpha = 0.10f),
            contentColor = Homex.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .then(if (active) Modifier.background(Homex.BrandGradient, ChipShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (toggle && active) {
                    Icon(HxIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (chevron) {
                    Spacer(Modifier.width(6.dp))
                    Icon(HxIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Search pill. On Google TV the keyboard pops up as soon as a text field gets focus, so the pill is
 * a plain button while browsing with the D-pad; OK turns it into a text field (and opens the keyboard).
 */
@Composable
private fun TitleField(state: TextFieldState, placeholder: String, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf(false) }
    val editRequester = remember { FocusRequester() }
    LaunchedEffect(editing) {
        if (!editing) return@LaunchedEffect
        repeat(10) {
            delay(16)
            if (editRequester.tryRequestFocus()) return@LaunchedEffect
        }
    }
    Surface(
        onClick = { editing = true },
        modifier = modifier.width(176.dp).height(40.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(ChipShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(BorderStroke(3.dp, Homex.Focus), shape = ChipShape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.10f),
            contentColor = Homex.TextSecondary,
            focusedContainerColor = Color.White.copy(alpha = 0.16f),
            focusedContentColor = Homex.TextPrimary,
        ),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .then(if (editing) Modifier.border(BorderStroke(3.dp, Homex.Violet), ChipShape) else Modifier)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(HxIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                if (state.text.isEmpty()) Text(placeholder, style = MaterialTheme.typography.titleSmall, color = Homex.TextTertiary)
                if (editing) {
                    var hadFocus by remember { mutableStateOf(false) }
                    BasicTextField(
                        state = state,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = MaterialTheme.typography.titleSmall.copy(color = Homex.TextPrimary),
                        cursorBrush = SolidColor(Homex.Violet),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(editRequester)
                            .onFocusChanged {
                                if (it.isFocused) hadFocus = true else if (hadFocus) editing = false
                            },
                    )
                } else if (state.text.isNotEmpty()) {
                    Text(state.text.toString(), style = MaterialTheme.typography.titleSmall, color = Homex.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ResultsGrid(
    viewModel: BrowseViewModel,
    state: BrowseUiState,
    imageUrls: ImageUrls,
    onOpenItem: (MediaItem) -> Unit,
) {
    val gridState = rememberLazyGridState(viewModel.scrollIndex, viewModel.scrollOffset)
    DisposableEffect(gridState) {
        onDispose {
            viewModel.scrollIndex = gridState.firstVisibleItemIndex
            viewModel.scrollOffset = gridState.firstVisibleItemScrollOffset
        }
    }

    // New filters: start from the top.
    var shownQuery by remember { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (state.query != shownQuery) {
            shownQuery = state.query
            gridState.scrollToItem(0)
        }
    }

    val prefetcher = rememberImagePrefetcher()
    // Load the next page when the user is within ~3 rows of the end.
    LaunchedEffect(gridState, state.items.size) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { last ->
                if (state.items.isNotEmpty() && last >= state.items.size - 24) viewModel.loadMore()
                // Posters for the next three rows.
                prefetcher.prefetch(state.items.drop(last + 1).take(GridColumns * 3).map { imageUrls.poster(it.posterPath) })
            }
    }

    // Back from a detail page: focus the poster that was opened.
    val restoreRequester = remember { FocusRequester() }
    val restoreKey = remember { viewModel.lastFocusedKey }
    LaunchedEffect(restoreKey, state.items.isNotEmpty()) {
        if (restoreKey == null || state.items.isEmpty()) return@LaunchedEffect
        repeat(20) {
            delay(32)
            if (restoreRequester.tryRequestFocus()) return@LaunchedEffect
        }
    }

    when {
        state.items.isEmpty() && state.loading -> SkeletonGrid()
        state.items.isEmpty() && state.error != null -> Message(state.error, "Prøv igen", viewModel::retry)
        state.items.isEmpty() -> Message(
            if (state.query.isFiltered) "Ingen titler matcher dine filtre." else "Biblioteket er tomt.",
            if (state.query.isFiltered) "Nulstil filtre" else null,
            viewModel::clearFilters,
        )
        else -> LazyVerticalGrid(
            modifier = Modifier.bleedStart(),
            state = gridState,
            columns = GridCells.Fixed(GridColumns),
            contentPadding = PaddingValues(start = RowBleed + 4.dp, end = 48.dp, top = 16.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(state.items, key = { _, item -> item.ratingKey }) { _, item ->
                PosterCard(
                    item = item,
                    imageUrl = imageUrls.poster(item.posterPath),
                    onClick = {
                        viewModel.lastFocusedKey = item.ratingKey
                        onOpenItem(item)
                    },
                    onFocused = {},
                    modifier = if (item.ratingKey == restoreKey) Modifier.focusRequester(restoreRequester) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun SkeletonGrid() {
    LazyVerticalGrid(
        modifier = Modifier.bleedStart(),
        columns = GridCells.Fixed(GridColumns),
        contentPadding = PaddingValues(start = RowBleed + 4.dp, end = 48.dp, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        userScrollEnabled = false,
    ) {
        items(18) { SkeletonCard(landscape = false) }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.items(count: Int, content: @Composable () -> Unit) =
    items(count) { content() }

@Composable
private fun Message(text: String, action: String?, onAction: () -> Unit) {
    Column(Modifier.padding(top = 48.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, color = Homex.TextSecondary)
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            HxButton(action, onAction)
        }
    }
}

/** Right-hand side panel with one list of choices; focus stays inside until a choice is made or Back. */
@Composable
private fun ChoicePanel(title: String, choices: List<Choice>, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val selectedRequester = remember { FocusRequester() }
    val selectedIndex = choices.indexOfFirst { it.selected }.coerceAtLeast(0)
    LaunchedEffect(Unit) {
        repeat(10) {
            delay(16)
            if (selectedRequester.tryRequestFocus()) return@LaunchedEffect
        }
    }
    Box(
        modifier
            .fillMaxHeight()
            .width(420.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, Homex.Background.copy(alpha = 0.96f), Homex.Background), endX = 120f)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 72.dp, end = 40.dp, top = 40.dp)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup(),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Homex.TextPrimary)
            Spacer(Modifier.height(16.dp))
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 3).coerceAtLeast(0)),
            ) {
                itemsIndexed(choices) { index, choice ->
                    ChoiceRow(
                        choice,
                        onClick = {
                            choice.onPick()
                            onDone()
                        },
                        modifier = if (index == selectedIndex) Modifier.focusRequester(selectedRequester) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(choice: Choice, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(46.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (choice.selected) Homex.TextPrimary else Homex.TextSecondary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(choice.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (choice.selected) Icon(HxIcons.Check, contentDescription = "Valgt", modifier = Modifier.size(20.dp))
        }
    }
}

private fun decadeLabel(decade: Int) = "${decade}'erne"

private fun choicesFor(picker: Picker, state: BrowseUiState, vm: BrowseViewModel): List<Choice> {
    val q: BrowseQuery = state.query
    return when (picker) {
        Picker.LIBRARY -> state.libraries.map { lib ->
            Choice(lib.title, q.libraryId == lib.id) { vm.setLibrary(lib.id) }
        } + Choice("Alle biblioteker (langsommere)", q.libraryId == null) { vm.setLibrary(null) }
        Picker.GENRE -> listOf(Choice("Alle genrer", q.genre == null) { vm.setGenre(null) }) +
            state.genres.map { g -> Choice(g.label, q.genre == g) { vm.setGenre(g) } }
        Picker.DECADE -> listOf(Choice("Alle årtier", q.decade == null) { vm.setDecade(null) }) +
            BrowseRepository.Decades.map { d -> Choice(decadeLabel(d), q.decade == d) { vm.setDecade(d) } }
        Picker.SORT -> SortOption.entries.map { s -> Choice(s.label, q.sort == s) { vm.setSort(s) } }
    }
}
