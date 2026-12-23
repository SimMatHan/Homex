package dk.simon.plexhome.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.recommend.Recommendation
import dk.simon.plexhome.recommend.HomeRecommendations
import dk.simon.plexhome.recommend.Recommender
import dk.simon.plexhome.recommend.popular.PopularSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RowKind { CONTINUE_WATCHING, TOP10, FOR_YOU, BECAUSE, SERVICE, RECENTLY_ADDED, LIBRARY }

sealed interface RowContent {
    data object Loading : RowContent
    data class Loaded(val items: List<MediaItem>) : RowContent
    data object Failed : RowContent
    /** A message instead of cards (e.g. not enough history yet). */
    data class Placeholder(val message: String) : RowContent
    data class Recommended(val recommendations: List<Recommendation>) : RowContent
    /** Netflix-style ranked row: (rank, item). */
    data class Ranked(val entries: List<Pair<Int, MediaItem>>) : RowContent
}

data class HomeRow(
    val id: String,
    val title: String,
    val kind: RowKind,
    val content: RowContent,
    /** For [RowKind.SERVICE]: the streaming service, shown as a coloured tag in the heading. */
    val service: PopularSource? = null,
)

/** Which card had focus, so it can get focus again when returning to the home screen. */
data class FocusTarget(val rowId: String, val ratingKey: String)

data class HomeUiState(
    val rows: List<HomeRow> = emptyList(),
    /** Set when nothing at all could be loaded (server offline, token revoked, …). */
    val error: String? = null,
    /** Short confirmation or error shown for a few seconds ("… er fjernet fra Fortsæt med at se"). */
    val notice: String? = null,
) {
    /**
     * Billboard titles: the best recommendations with artwork, else what's in progress, else new.
     * Episodes/seasons are skipped (the billboard shows whole titles).
     */
    val featured: List<MediaItem>
        get() {
            fun row(id: String) = rows.firstOrNull { it.id == id }?.content
            val recommended = (row(HomeViewModel.FOR_YOU_ID) as? RowContent.Recommended)?.recommendations?.map { it.item }
            val recent = (row(HomeViewModel.RECENT_ID) as? RowContent.Loaded)?.items
            return (recommended.orEmpty() + recent.orEmpty())
                .filter { it.backdropPath != null && (it.type == MediaType.MOVIE || it.type == MediaType.SHOW) }
                .distinctBy { it.ratingKey }
                .take(6)
        }
}

/**
 * Loads the home rows in parallel and publishes each row as soon as it arrives,
 * so the first rows render while library rows are still loading.
 */
class HomeViewModel(
    private val repository: LibraryRepository,
    private val recommender: Recommender? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Called with fresh "continue watching" items (used to update Google TV's Watch Next row). */
    private val onContinueWatching: (List<MediaItem>) -> Unit = {},
    /** Settings → "Mindste score": recommendations below it are left out; null = all. */
    private val minScore: Double? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var job: Job? = null

    /** Survives navigation to a detail page and back (the ViewModel outlives the composable). */
    var lastFocused: FocusTarget? = null

    /** ServerHealth generation this ViewModel last loaded for (-1 = not seen yet). */
    var seenGeneration = -1

    init {
        load()
    }

    fun retry() = load()

    private var resumedOnce = false

    /** Called whenever the home screen becomes visible; skips the first time (initial load). */
    fun onResumed() {
        if (!resumedOnce) {
            resumedOnce = true
            return
        }
        if (_state.value.error != null) return
        viewModelScope.launch { refreshContinueWatching() }
    }

    /**
     * Long-press action: hides [item] from "Fortsæt med at se". The card disappears at once and
     * comes back if the server refuses.
     */
    fun removeFromContinueWatching(item: MediaItem) {
        val before = continueItems() ?: return
        setContinueItems(before.filterNot { it.ratingKey == item.ratingKey })
        viewModelScope.launch {
            val ok = runCatchingNonCancel { repository.removeFromContinueWatching(item.ratingKey) } != null
            if (ok) {
                onContinueWatching(continueItems().orEmpty())
                notify("${item.title} er fjernet fra Fortsæt med at se")
            } else {
                setContinueItems(before)
                notify("Kunne ikke fjerne ${item.title}. Prøv igen.")
            }
        }
    }

    /** Long-press action: marks [item] as watched; for an episode the next one takes its place. */
    fun markWatched(item: MediaItem) {
        val before = continueItems() ?: return
        setContinueItems(before.filterNot { it.ratingKey == item.ratingKey })
        viewModelScope.launch {
            val ok = runCatchingNonCancel { repository.markWatched(item.ratingKey) } != null
            if (ok) {
                notify("${item.episodeLabel?.let { "$it af " } ?: ""}${item.title} er markeret som set")
                refreshContinueWatching()
            } else {
                setContinueItems(before)
                notify("Kunne ikke markere ${item.title} som set. Prøv igen.")
            }
        }
    }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    private fun notify(message: String) = _state.update { it.copy(notice = message) }

    private fun continueItems(): List<MediaItem>? =
        (_state.value.rows.firstOrNull { it.id == CONTINUE_ID }?.content as? RowContent.Loaded)?.items

    /** Replaces the row's cards; an empty row disappears, a restored row comes back first. */
    private fun setContinueItems(items: List<MediaItem>) = _state.update { state ->
        val others = state.rows.filterNot { it.id == CONTINUE_ID }
        val row = HomeRow(CONTINUE_ID, "Fortsæt med at se", RowKind.CONTINUE_WATCHING, RowContent.Loaded(items))
        state.copy(rows = if (items.isEmpty()) others else listOf(row) + others)
    }

    /** Quietly reloads only "continue watching" (e.g. after watching in the Plex app). */
    internal suspend fun refreshContinueWatching() {
        val items = runCatchingNonCancel { repository.continueWatching() } ?: return
        onContinueWatching(items)
        setContinueItems(items)
        PlexLog.i("Continue watching refreshed (${items.size} items)")
    }

    private fun load() {
        job?.cancel()
        _state.value = HomeUiState(rows = initialRows())
        job = viewModelScope.launch {
            val started = clock()
            coroutineScope {
                val continueWatching = async {
                    loadRow(CONTINUE_ID) { repository.continueWatching().also(onContinueWatching) }
                }
                val recent = async { loadRow(RECENT_ID) { repository.recentlyAdded() } }
                val libraries = async { runCatchingNonCancel { repository.libraries() } }

                val libs = libraries.await()
                libs?.let(::addLibraryRows)
                val okTop = continueWatching.await() or recent.await()
                PlexLog.i("Home top rows loaded in ${clock() - started} ms")

                if (!okTop && libs == null) {
                    _state.value = HomeUiState(
                        error = "Kunne ikke hente data fra Plex-serveren. Den er måske offline.",
                    )
                    return@coroutineScope
                }

                libs.orEmpty().map { library ->
                    async { loadRow(libraryRowId(library)) { repository.libraryItems(library.id).items } }
                }.forEach { it.await() }
                PlexLog.i("Home fully loaded in ${clock() - started} ms (${libs.orEmpty().size} libraries)")

                // Recommendations need ~20 extra requests; start them once the visible rows are in.
                loadRecommendations()
            }
        }
    }

    private fun initialRows() = listOf(
        HomeRow(CONTINUE_ID, "Fortsæt med at se", RowKind.CONTINUE_WATCHING, RowContent.Loading),
        HomeRow(
            FOR_YOU_ID,
            "Udvalgt til dig",
            RowKind.FOR_YOU,
            if (recommender != null) RowContent.Loading else RowContent.Placeholder("Anbefalinger er slået fra."),
        ),
        HomeRow(RECENT_ID, "Nyligt tilføjet", RowKind.RECENTLY_ADDED, RowContent.Loading),
    )

    private suspend fun loadRecommendations() {
        val recommender = recommender ?: return
        val home = runCatchingNonCancel { recommender.home(RECOMMENDATIONS, minScore) }
        val recs = home?.forYou
        val content = when {
            recs == null -> RowContent.Failed
            recs.isEmpty() -> RowContent.Placeholder("Se lidt mere, så dukker der anbefalinger op her.")
            else -> RowContent.Recommended(recs)
        }
        _state.update { state ->
            val rows = state.rows.map { if (it.id == FOR_YOU_ID) it.copy(content = content) else it }
            val extra = home?.let(::recommendationRows).orEmpty().filter { e -> rows.none { it.id == e.id } }
            if (extra.isEmpty()) return@update state.copy(rows = rows)
            val at = rows.indexOfFirst { it.id == FOR_YOU_ID } + 1
            state.copy(rows = rows.toMutableList().apply { addAll(at.coerceIn(0, size), extra) })
        }
    }

    private fun addLibraryRows(libraries: List<Library>) = _state.update { state ->
        state.copy(
            rows = state.rows + libraries.map {
                HomeRow(libraryRowId(it), it.title, RowKind.LIBRARY, RowContent.Loading)
            },
        )
    }

    /** Returns true when the row loaded. */
    private suspend fun loadRow(id: String, block: suspend () -> List<MediaItem>): Boolean {
        val items = runCatchingNonCancel(block)
        val content = if (items == null) RowContent.Failed else RowContent.Loaded(items)
        _state.update { state ->
            state.copy(
                rows = state.rows
                    .map { if (it.id == id) it.copy(content = content) else it }
                    // An empty "continue watching" row is just noise.
                    .filterNot { it.id == CONTINUE_ID && it.content == RowContent.Loaded(emptyList()) },
            )
        }
        return items != null
    }

    private suspend fun <T> runCatchingNonCancel(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PlexLog.w("Home row failed", e)
        null
    }

    companion object {
        const val CONTINUE_ID = "continue"
        const val FOR_YOU_ID = "for-you"
        const val RECENT_ID = "recent"
        const val TOP10_ID = "top10"
        const val RECOMMENDATIONS = 20
        fun libraryRowId(library: Library) = "library-${library.id}"

        /**
         * Rows that follow "Til dig": the Top 10s, "Fordi du så X" and one shelf per streaming
         * service, interleaved so two similar rows are never next to each other.
         */
        internal fun recommendationRows(home: HomeRecommendations): List<HomeRow> {
            // Netflix publishes separate Top 10s for films and TV, so they get separate ranked rows.
            val inTop10 = home.forYou.filter { it.top10Rank != null }
            fun ranked(type: MediaType) = inTop10.filter { it.item.type == type }.map { it.top10Rank!! to it.item }.sortedBy { it.first }
            val top10 = listOfNotNull(
                ranked(MediaType.MOVIE).takeIf { it.size >= 2 }?.let {
                    HomeRow(TOP10_ID + "-movies", "Top 10 film på Netflix i Danmark – og hos dig", RowKind.TOP10, RowContent.Ranked(it))
                },
                ranked(MediaType.SHOW).takeIf { it.size >= 2 }?.let {
                    HomeRow(TOP10_ID + "-shows", "Top 10 serier på Netflix i Danmark – og hos dig", RowKind.TOP10, RowContent.Ranked(it))
                },
            )
            val because = home.because.map {
                HomeRow("because-${it.anchor.ratingKey}", "Fordi du så ${it.anchor.title}", RowKind.BECAUSE, RowContent.Recommended(it.entries))
            }
            val shelves = home.shelves.map {
                HomeRow(
                    "service-${it.service.name}",
                    "Det bedste fra ${it.service.label} – klar hos dig",
                    RowKind.SERVICE,
                    RowContent.Recommended(it.entries),
                    service = it.service,
                )
            }
            // Top 10s, then alternate: because, two shelves, because, the remaining shelves.
            val result = top10.toMutableList()
            val becauseQueue = ArrayDeque(because)
            becauseQueue.removeFirstOrNull()?.let(result::add)
            shelves.forEachIndexed { index, shelf ->
                result += shelf
                if (index == 1) becauseQueue.removeFirstOrNull()?.let(result::add)
            }
            result += becauseQueue
            return result
        }
    }
}
