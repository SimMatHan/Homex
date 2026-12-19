package dk.simon.plexhome.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.nextEpisode
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.domain.Season
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val loading: Boolean = true,
    val item: MediaItem? = null,
    val seasons: List<Season> = emptyList(),
    val selectedSeason: Season? = null,
    val episodes: List<MediaItem> = emptyList(),
    val episodesLoading: Boolean = false,
    /** Next episode to watch (shows only); highlighted and used by the play button. */
    val nextEpisode: MediaItem? = null,
    val error: String? = null,
)

class DetailViewModel(
    private val ratingKey: String,
    private val initialSeasonNumber: Int?,
    private val repository: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private var episodesJob: Job? = null

    init {
        load()
    }

    fun retry() = load()

    private var resumedOnce = false

    /** After watching (internal player or Plex app), refresh resume positions quietly. */
    fun onResumed() {
        if (!resumedOnce) {
            resumedOnce = true
            return
        }
        val current = _state.value
        if (current.item == null) return
        viewModelScope.launch {
            runCatching { repository.item(ratingKey) }.getOrNull()?.let { fresh ->
                _state.update { it.copy(item = fresh, nextEpisode = fresh.onDeck ?: it.nextEpisode) }
            }
            current.selectedSeason?.let { season ->
                runCatching { repository.episodes(season.ratingKey) }.getOrNull()?.let { eps ->
                    _state.update { it.copy(episodes = eps) }
                }
            }
        }
    }

    private fun load() {
        _state.value = DetailUiState()
        viewModelScope.launch {
            try {
                val item = repository.item(ratingKey) ?: error("Titlen findes ikke længere")
                _state.update { it.copy(item = item, loading = false) }
                if (item.type == MediaType.SHOW) loadShow(item)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlexLog.w("Detail $ratingKey failed", e)
                _state.update { it.copy(loading = false, error = "Kunne ikke hente titlen.") }
            }
        }
    }

    private suspend fun loadShow(show: MediaItem) {
        val seasons = repository.seasons(show.ratingKey)
        val season = pickInitialSeason(seasons, initialSeasonNumber, show.onDeck)
        _state.update { it.copy(seasons = seasons, nextEpisode = show.onDeck) }
        if (season != null) selectSeason(season)
    }

    fun selectSeason(season: Season) {
        if (_state.value.selectedSeason == season && _state.value.episodes.isNotEmpty()) return
        _state.update { it.copy(selectedSeason = season, episodesLoading = true) }
        episodesJob?.cancel()
        episodesJob = viewModelScope.launch {
            try {
                val episodes = repository.episodes(season.ratingKey)
                val show = _state.value.item
                _state.update {
                    it.copy(
                        episodes = episodes,
                        episodesLoading = false,
                        // Without Plex on-deck info, fall back to the first unwatched episode we can see.
                        nextEpisode = it.nextEpisode ?: show?.let { s -> nextEpisode(s, episodes) },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlexLog.w("Episodes for season ${season.ratingKey} failed", e)
                _state.update { it.copy(episodes = emptyList(), episodesLoading = false) }
            }
        }
    }
}

/**
 * Season to open: the one asked for (e.g. coming from an episode), else the season of the
 * next episode, else the first season that is not fully watched, else the first.
 */
internal fun pickInitialSeason(seasons: List<Season>, requested: Int?, onDeck: MediaItem?): Season? =
    seasons.firstOrNull { requested != null && it.number == requested }
        ?: seasons.firstOrNull { onDeck?.seasonNumber != null && it.number == onDeck.seasonNumber }
        ?: seasons.firstOrNull { it.number > 0 && it.watchedCount < it.episodeCount }
        ?: seasons.firstOrNull()
