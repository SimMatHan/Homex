package dk.simon.plexhome.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.ui.home.FocusTarget
import dk.simon.plexhome.ui.home.HomeRow
import dk.simon.plexhome.ui.home.RowContent
import dk.simon.plexhome.ui.home.RowKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowseUiState(
    val rows: List<HomeRow> = emptyList(),
    val featured: List<MediaItem> = emptyList(),
    val empty: Boolean = false,
)

/** "Film" and "Serier": newest and best rated per library of that type. */
class BrowseViewModel(
    private val repository: LibraryRepository,
    private val type: LibraryType,
) : ViewModel() {

    private val _state = MutableStateFlow(BrowseUiState())
    val state: StateFlow<BrowseUiState> = _state.asStateFlow()

    var lastFocused: FocusTarget? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val libraries = try {
            repository.libraries().filter { it.type == type }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PlexLog.w("Browse $type failed", e)
            emptyList()
        }
        if (libraries.isEmpty()) {
            _state.value = BrowseUiState(empty = true)
            return
        }
        val specs = libraries.flatMap { lib ->
            listOf(
                Triple("${lib.id}-new", "Nyligt tilføjet · ${lib.title}", mapOf("sort" to "addedAt:desc")),
                Triple("${lib.id}-best", "Bedst bedømte · ${lib.title}", mapOf("sort" to "audienceRating:desc", "unwatched" to "1")),
            )
        }
        _state.value = BrowseUiState(rows = specs.map { (id, title, _) -> HomeRow(id, title, RowKind.LIBRARY, RowContent.Loading) })
        specs.map { (id, _, filters) ->
            viewModelScope.async {
                val libraryId = id.substringBefore('-')
                val items = runCatching { repository.filteredItems(libraryId, filters, ROW_SIZE) }.getOrNull()
                _state.update { s ->
                    val rows = s.rows.map { if (it.id == id) it.copy(content = items?.let(RowContent::Loaded) ?: RowContent.Failed) else it }
                    s.copy(rows = rows, featured = featuredFrom(rows))
                }
            }
        }.awaitAll()
    }

    private fun featuredFrom(rows: List<HomeRow>): List<MediaItem> =
        rows.filter { it.id.endsWith("-best") }
            .flatMap { (it.content as? RowContent.Loaded)?.items.orEmpty().take(3) }
            .filter { it.backdropPath != null }
            .take(6)

    private companion object {
        const val ROW_SIZE = 30
    }
}
