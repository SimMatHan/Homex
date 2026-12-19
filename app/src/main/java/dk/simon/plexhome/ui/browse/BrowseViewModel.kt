package dk.simon.plexhome.ui.browse

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.BrowseQuery
import dk.simon.plexhome.data.pms.BrowseRepository
import dk.simon.plexhome.data.pms.GenreOption
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.SortOption
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowseUiState(
    val query: BrowseQuery,
    val libraries: List<Library> = emptyList(),
    val genres: List<GenreOption> = emptyList(),
    val items: List<MediaItem> = emptyList(),
    val total: Int? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

/** "Film" / "Serier": filter bar (search, library, genre, decade, sort, unwatched) + paged grid. */
class BrowseViewModel(
    private val library: LibraryRepository,
    private val browse: BrowseRepository,
    type: LibraryType,
) : ViewModel() {

    /** Search-in-tab text field; changes are debounced into [BrowseQuery.title]. */
    val titleField = TextFieldState()

    private val _state = MutableStateFlow(BrowseUiState(BrowseQuery(type)))
    val state: StateFlow<BrowseUiState> = _state.asStateFlow()

    /** Survives the trip to a detail page and back (the tab's composition is disposed meanwhile). */
    var lastFocusedKey: String? = null

    /** ServerHealth generation this ViewModel last loaded for (-1 = not seen yet). */
    var seenGeneration = -1
    var scrollIndex = 0
    var scrollOffset = 0

    private var pageJob: Job? = null
    private var endReached = false

    init {
        viewModelScope.launch {
            val libraries = runCatching { library.libraries().filter { it.type == type } }.getOrDefault(emptyList())
            // Default to the biggest library: "all libraries" is ~5 s on this server without filters.
            val sizes = libraries.associateWith { lib -> runCatching { library.libraryItems(lib.id, 0, 1).totalSize }.getOrDefault(0) }
            val default = sizes.maxByOrNull { it.value }?.key
            _state.update { it.copy(libraries = libraries, query = it.query.copy(libraryId = default?.id)) }
            reload()
            val genres = browse.genres(libraries)
            _state.update { it.copy(genres = genres) }
        }
        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            snapshotFlow { titleField.text.toString() }
                .drop(1)
                .debounce(400)
                .distinctUntilChanged()
                .collect { text -> setQuery { it.copy(title = text) } }
        }
    }

    fun setLibrary(libraryId: String?) = setQuery { it.copy(libraryId = libraryId) }
    fun setGenre(genre: GenreOption?) = setQuery { it.copy(genre = genre) }
    fun setDecade(decade: Int?) = setQuery { it.copy(decade = decade) }
    fun setSort(sort: SortOption) = setQuery { it.copy(sort = sort) }
    fun toggleUnwatched() = setQuery { it.copy(unwatchedOnly = !it.unwatchedOnly) }

    fun clearFilters() {
        titleField.edit { replace(0, length, "") }
        setQuery { BrowseQuery(it.type, libraryId = it.libraryId) }
    }

    fun retry() = reload()

    private fun setQuery(change: (BrowseQuery) -> BrowseQuery) {
        val next = change(_state.value.query)
        if (next == _state.value.query) return
        lastFocusedKey = null
        scrollIndex = 0
        scrollOffset = 0
        _state.update { it.copy(query = next) }
        reload()
    }

    private fun reload() {
        pageJob?.cancel()
        endReached = false
        _state.update { it.copy(items = emptyList(), total = null, loading = true, error = null) }
        loadMore()
    }

    /** Called by the grid when the user gets near the end of what is loaded. */
    fun loadMore() {
        if (endReached || pageJob?.isActive == true) return
        val query = _state.value.query
        val start = _state.value.items.size
        pageJob = viewModelScope.launch {
            try {
                val page = browse.page(query, start, PAGE_SIZE)
                if (_state.value.query != query) return@launch
                endReached = !page.hasMore || page.items.isEmpty()
                _state.update { it.copy(items = it.items + page.items, total = page.totalSize, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlexLog.w("Browse page failed", e)
                _state.update { it.copy(loading = false, error = "Kunne ikke hente titler.") }
            }
        }
    }

    companion object {
        const val PAGE_SIZE = 60
    }
}
