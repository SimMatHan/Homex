package dk.simon.plexhome.ui.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.tvguide.ProgramDetails
import dk.simon.plexhome.tvguide.TvChannel
import dk.simon.plexhome.tvguide.TvGuideRepository
import dk.simon.plexhome.tvguide.TvProgram
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

data class GuideUiState(
    val channels: List<TvChannel> = emptyList(),
    val programs: Map<String, List<TvProgram>> = emptyMap(),
    val now: Instant = Instant.EPOCH,
    val loading: Boolean = true,
    val error: String? = null,
)

/** Keeps "now" ticking so progress bars move and ended programmes drop off. */
private const val TICK_MILLIS = 30_000L
private const val RELOAD_MILLIS = 15 * 60_000L

/** "Nu & senere": every channel with what is on now and next. */
class GuideViewModel(private val guide: TvGuideRepository) : ViewModel() {

    private val _state = MutableStateFlow(GuideUiState(now = guide.now()))
    val state: StateFlow<GuideUiState> = _state.asStateFlow()
    private val details = DetailsCache(guide)

    /** Remembers the focused programme across trips to the channel page. */
    var lastFocused: String? = null

    init {
        viewModelScope.launch {
            while (true) {
                load()
                repeat((RELOAD_MILLIS / TICK_MILLIS).toInt()) {
                    delay(TICK_MILLIS)
                    _state.update { it.copy(now = guide.now()) }
                }
            }
        }
    }

    fun retry() {
        viewModelScope.launch { load() }
    }

    suspend fun details(program: TvProgram): ProgramDetails? = details.get(program)

    private suspend fun load() {
        try {
            val channels = guide.channels()
            val programs = guide.upcoming()
            _state.value = GuideUiState(channels, programs, guide.now(), loading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PlexLog.w("TV guide failed", e)
            _state.update { it.copy(loading = false, error = "TV-guiden kunne ikke hentes. Tjek internetforbindelsen.") }
        }
    }
}

data class ChannelDayUiState(
    val channel: TvChannel? = null,
    val date: LocalDate,
    val dates: List<LocalDate>,
    val programs: List<TvProgram> = emptyList(),
    val now: Instant,
    val loading: Boolean = true,
    val error: String? = null,
)

/** One channel's whole day, with the next six days one click away. */
class ChannelDayViewModel(private val guide: TvGuideRepository, private val channelId: String) : ViewModel() {

    private val today = guide.today()
    private val _state = MutableStateFlow(
        ChannelDayUiState(date = today, dates = (0L..6L).map { today.plusDays(it) }, now = guide.now()),
    )
    val state: StateFlow<ChannelDayUiState> = _state.asStateFlow()
    private val details = DetailsCache(guide)

    init {
        select(today)
        viewModelScope.launch {
            while (true) {
                delay(TICK_MILLIS)
                _state.update { it.copy(now = guide.now()) }
            }
        }
    }

    fun select(date: LocalDate) {
        _state.update { it.copy(date = date, loading = true, error = null) }
        viewModelScope.launch {
            try {
                val channel = guide.channels().firstOrNull { it.id == channelId }
                val programs = guide.day(date)[channelId].orEmpty()
                if (_state.value.date == date) {
                    _state.update { it.copy(channel = channel, programs = programs, loading = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlexLog.w("Channel day failed", e)
                _state.update { it.copy(loading = false, error = "Programmet kunne ikke hentes.") }
            }
        }
    }

    suspend fun details(program: TvProgram): ProgramDetails? = details.get(program)
}

private class DetailsCache(private val guide: TvGuideRepository) {
    private val cache = HashMap<String, ProgramDetails?>()
    suspend fun get(program: TvProgram): ProgramDetails? =
        cache[program.id] ?: guide.details(program).also { cache[program.id] = it }
}
