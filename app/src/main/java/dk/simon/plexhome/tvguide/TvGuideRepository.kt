package dk.simon.plexhome.tvguide

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class TvChannel(val id: String, val name: String, val logoUrl: String?, val live: LiveTarget?)

data class TvProgram(
    val id: String,
    val channelId: String,
    val title: String,
    val start: Instant,
    val end: Instant,
    val categories: List<String> = emptyList(),
    val live: Boolean = false,
    val premiere: Boolean = false,
    val rerun: Boolean = false,
) {
    fun isOnAt(time: Instant): Boolean = !time.isBefore(start) && time.isBefore(end)
    fun hasEndedAt(time: Instant): Boolean = !time.isBefore(end)

    /** 0..1 of the way through at [time]. */
    fun progressAt(time: Instant): Float {
        val total = Duration.between(start, end).seconds.coerceAtLeast(1)
        return (Duration.between(start, time).seconds.toFloat() / total).coerceIn(0f, 1f)
    }
}

data class ProgramDetails(
    val description: String?,
    val imageUrl: String?,
    /** "S2 · E5", "Afsnit 1502" or null. */
    val episode: String?,
    val year: Int?,
    val originalTitle: String?,
)

/**
 * Danish TV guide from TVTid: the channels in [LiveTargets], a day's programmes for all of them in
 * one request (cached 30 min), and "now & next" across midnight.
 */
class TvGuideRepository(
    private val api: TvTidApi,
    private val clock: () -> Instant = Instant::now,
    val zone: ZoneId = ZoneId.of("Europe/Copenhagen"),
    private val cacheMillis: Long = 30 * 60 * 1000L,
) {
    private val mutex = Mutex()
    private var channelCache: List<TvChannel>? = null
    private val dayCache = HashMap<LocalDate, Pair<Instant, Map<String, List<TvProgram>>>>()

    fun now(): Instant = clock()
    fun today(): LocalDate = LocalDate.ofInstant(clock(), zone)

    suspend fun channels(): List<TvChannel> = mutex.withLock {
        channelCache?.let { return it }
        val known = runCatching { api.channels().channels }.getOrDefault(emptyList()).associateBy { it.id }
        val result = LiveTargets.channels.mapNotNull { (id, target) ->
            val channel = known[id] ?: return@mapNotNull null
            TvChannel(id, channel.title.trim(), channel.logo ?: channel.icon, target)
        }
        if (result.isNotEmpty()) channelCache = result
        result
    }

    /** Every channel's programmes for [date], sorted by start. */
    suspend fun day(date: LocalDate): Map<String, List<TvProgram>> {
        mutex.withLock {
            dayCache[date]?.let { (at, data) -> if (Duration.between(at, clock()).toMillis() < cacheMillis) return data }
        }
        val ids = channels().map { it.id }
        val data = api.dayview(date.toString(), ids).associate { day ->
            day.id to day.programs.map { it.toProgram(day.id) }.sortedBy { it.start }
        }
        mutex.withLock { dayCache[date] = clock() to data }
        return data
    }

    /**
     * What is on now and what comes next per channel. TVTid's days run from early morning, so
     * yesterday is included at night and tomorrow in the evening.
     */
    suspend fun upcoming(): Map<String, List<TvProgram>> = coroutineScope {
        val now = clock()
        val today = today()
        val hour = now.atZone(zone).hour
        val dates = listOfNotNull(
            today.minusDays(1).takeIf { hour < 6 },
            today,
            today.plusDays(1).takeIf { hour >= 18 },
        )
        val days = dates.map { async { runCatching { day(it) }.getOrNull() } }.awaitAll().filterNotNull()
        if (days.isEmpty()) error("TV-guiden kunne ikke hentes")
        upcomingFrom(days, now)
    }

    suspend fun details(program: TvProgram): ProgramDetails? = runCatching {
        val p = api.program(program.channelId, program.id).program
        ProgramDetails(
            description = p.desc?.trim()?.takeIf { it.isNotEmpty() },
            imageUrl = p.imgs?.images?.firstOrNull()?.url,
            episode = p.series?.let { s ->
                when {
                    (s.season ?: 0) > 0 && s.episode != null -> "S${s.season} · E${s.episode}"
                    s.episode != null && s.episode > 0 -> "Afsnit ${s.episode}"
                    else -> null
                }
            },
            year = p.prodYear?.takeIf { it > 1900 },
            originalTitle = p.orgTitle?.takeIf { !it.equals(p.title, ignoreCase = true) && it.isNotBlank() },
        )
    }.getOrNull()

    companion object {
        internal fun TvTidProgram.toProgram(channelId: String) = TvProgram(
            id = id,
            channelId = channelId,
            title = title.trim(),
            start = Instant.ofEpochSecond(start),
            end = Instant.ofEpochSecond(stop),
            categories = categories.filterNot { it == "Programmer" },
            live = live,
            premiere = premiere,
            rerun = rerun,
        )

        /** Merges several days, drops what has ended, removes duplicates at day borders. */
        internal fun upcomingFrom(days: List<Map<String, List<TvProgram>>>, now: Instant): Map<String, List<TvProgram>> {
            val channelIds = days.flatMap { it.keys }.distinct()
            return channelIds.associateWith { id ->
                days.flatMap { it[id].orEmpty() }
                    .distinctBy { it.id to it.start }
                    .filterNot { it.hasEndedAt(now) }
                    .sortedBy { it.start }
            }
        }
    }
}
