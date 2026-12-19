package dk.simon.plexhome.ui.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.playback.LaunchResult
import dk.simon.plexhome.playback.PlaybackService
import dk.simon.plexhome.playback.PlaybackStrategy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HandoffTestState(
    val candidates: List<MediaItem> = emptyList(),
    val selected: MediaItem? = null,
    val fromStart: Boolean = false,
    val running: Boolean = false,
    val log: List<String> = emptyList(),
)

/** Runs one playback strategy at a time against a chosen title and logs exactly what was sent. */
class HandoffTestViewModel(
    private val repository: LibraryRepository,
    private val playback: PlaybackService,
) : ViewModel() {

    private val _state = MutableStateFlow(HandoffTestState())
    val state: StateFlow<HandoffTestState> = _state.asStateFlow()
    private val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    init {
        viewModelScope.launch {
            val items = runCatching { repository.continueWatching() + repository.recentlyAdded() }.getOrDefault(emptyList())
            val candidates = pickCandidates(items)
            _state.update { it.copy(candidates = candidates, selected = candidates.firstOrNull()) }
        }
    }

    fun select(item: MediaItem) = _state.update { it.copy(selected = item) }
    fun toggleFromStart() = _state.update { it.copy(fromStart = !it.fromStart) }

    fun run(strategy: PlaybackStrategy) {
        val item = _state.value.selected ?: return
        if (_state.value.running) return
        _state.update { it.copy(running = true) }
        viewModelScope.launch {
            val outcome = playback.play(item, _state.value.fromStart, listOf(strategy))
            val lines = buildList {
                add("${now()} [$strategy] ${item.describe()} fraStart=${_state.value.fromStart}")
                outcome.played?.let { add("    afspiller: ${it.describe()} offset=${(it.viewOffsetMillis ?: 0) / 1000}s") }
                    ?: add("    kunne ikke finde noget at afspille")
                outcome.attempts.forEach { result ->
                    add(
                        when (result) {
                            is LaunchResult.Launched -> "    SENDT: ${result.detail}"
                            is LaunchResult.Unavailable -> "    IKKE MULIG: ${result.reason}"
                        },
                    )
                }
            }
            _state.update { it.copy(running = false, log = (lines + it.log).take(40)) }
        }
    }

    private fun now() = time.format(Date())
}

private fun MediaItem.describe(): String =
    listOfNotNull(type.name.lowercase(), "\"$title\"", episodeLabel, "#$ratingKey").joinToString(" ")

/** A movie and an episode in progress, a next-up episode, and a show – the cases worth testing. */
internal fun pickCandidates(items: List<MediaItem>): List<MediaItem> {
    val picks = listOfNotNull(
        items.firstOrNull { it.type == MediaType.MOVIE && it.progress != null },
        items.firstOrNull { it.type == MediaType.EPISODE && it.progress != null },
        items.firstOrNull { it.type == MediaType.EPISODE && it.progress == null },
        items.firstOrNull { it.type == MediaType.MOVIE && it.progress == null },
        items.firstOrNull { it.type == MediaType.SEASON }?.let { season ->
            season.showRatingKey?.let { MediaItem(it, MediaType.SHOW, season.title) }
        },
    )
    return picks.distinctBy { it.ratingKey }
}
