package dk.simon.plexhome.recommend

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** "Til dig". Implementations: [RuleBasedRecommender] now, a Claude-based one later (phase 5b). */
interface Recommender {
    /** [minScore]: only titles with at least this IMDb/TMDB score (see [meetsScore]); null = all. */
    suspend fun recommend(limit: Int = 20, minScore: Double? = null): List<Recommendation>

    /** "Til dig" plus the extra rows (service shelves, "Fordi du så X"). */
    suspend fun home(limit: Int = 20, minScore: Double? = null): HomeRecommendations =
        HomeRecommendations(recommend(limit, minScore))
}

/** History and candidate titles, fetched per library. Split out so the recommender can be tested. */
interface RecommendationSource {
    suspend fun libraries(): List<Library>
    /** The user's own watched titles (per user on shared servers), most recent first. */
    suspend fun watched(library: Library): List<MediaItem>
    /** Unwatched titles: best rated and newest. */
    suspend fun candidates(library: Library): List<MediaItem>
    /** In-progress titles; not recommended again, but they count (half) towards taste. */
    suspend fun inProgress(): List<MediaItem>
    /** Plex's similar titles for [item] (library/metadata/{id}/related, *.similar hubs). */
    suspend fun related(item: MediaItem): List<MediaItem> = emptyList()
}

/**
 * Plex filters verified with curl. Deliberately not using /status/sessions/history: on a shared
 * server it can expose other users' history.
 */
class PlexRecommendationSource(private val repository: () -> LibraryRepository) : RecommendationSource {

    override suspend fun libraries() = repository().libraries()

    override suspend fun watched(library: Library): List<MediaItem> {
        val filter = if (library.type == LibraryType.SHOW) "viewedLeafCount>>" else "viewCount>>"
        return repository().filteredItems(library.id, mapOf(filter to "1", "sort" to "lastViewedAt:desc"), WATCHED_PER_LIBRARY)
    }

    override suspend fun candidates(library: Library): List<MediaItem> = coroutineScope {
        val repo = repository()
        val bestRated = async { repo.filteredItems(library.id, mapOf("unwatched" to "1", "sort" to "audienceRating:desc"), BEST_RATED_PER_LIBRARY) }
        val newest = async { repo.filteredItems(library.id, mapOf("unwatched" to "1", "sort" to "addedAt:desc"), NEWEST_PER_LIBRARY) }
        bestRated.await() + newest.await()
    }

    override suspend fun inProgress(): List<MediaItem> = repository().continueWatching()

    override suspend fun related(item: MediaItem): List<MediaItem> = repository().related(item.ratingKey)

    companion object {
        const val WATCHED_PER_LIBRARY = 100
        const val BEST_RATED_PER_LIBRARY = 80
        const val NEWEST_PER_LIBRARY = 40
    }
}

/**
 * Phase 5a: rule-based recommendations from the user's own history. No external services.
 * Results are cached in memory for [cacheMillis].
 */
class RuleBasedRecommender(
    private val source: RecommendationSource,
    private val clock: () -> Long = System::currentTimeMillis,
    private val cacheMillis: Long = 6 * 60 * 60 * 1000L,
) : Recommender {

    private val mutex = Mutex()
    /** Per minimum score, so changing the setting does not wipe the other result. */
    private val cached = HashMap<Double?, Pair<Long, HomeRecommendations>>()
    private val requests = Semaphore(4) // be gentle with the (remote) server

    override suspend fun recommend(limit: Int, minScore: Double?): List<Recommendation> = home(limit, minScore).forYou.take(limit)

    override suspend fun home(limit: Int, minScore: Double?): HomeRecommendations = mutex.withLock {
        cached[minScore]?.let { (at, recs) -> if (clock() - at < cacheMillis) return recs }
        val started = clock()
        val result = compute(limit, minScore)
        PlexLog.i("Recommendations (min $minScore): ${result.forYou.size} (+${result.because.size} because-rows) in ${clock() - started} ms")
        cached[minScore] = clock() to result
        result
    }

    private suspend fun compute(limit: Int, minScore: Double?): HomeRecommendations = coroutineScope {
        val libraries = source.libraries()
        val inProgress = async { runCatching { source.inProgress() }.getOrDefault(emptyList()) }
        val perLibrary = libraries.map { library ->
            async {
                requests.withPermit {
                    val watched = runCatching { source.watched(library) }.getOrDefault(emptyList())
                    val candidates = runCatching { source.candidates(library) }.getOrDefault(emptyList())
                    watched to candidates
                }
            }
        }.awaitAll()

        val progress = inProgress.await()
        val watched = perLibrary.flatMap { it.first } + progress.filter { it.type == MediaType.MOVIE }
        val profile = TasteProfile.build(watched, nowSeconds = clock() / 1000)
        if (profile.isEmpty) return@coroutineScope HomeRecommendations(emptyList())

        // Never recommend something already watched or in progress (incl. shows via their episodes).
        val exclude = buildSet {
            watched.forEach { add(it.ratingKey) }
            progress.forEach { add(it.ratingKey); it.showRatingKey?.let(::add) }
        }
        val candidates = perLibrary.flatMap { it.second }.filterNot { it.ratingKey in exclude }.filter { it.meetsScore(minScore) }
        PlexLog.i("Recommendations: profile from ${profile.sources.size} titles, ${candidates.size} candidates")
        val forYou = withMatch(RuleBasedScorer.rank(candidates, profile, limit), profile)
        val because = BecauseYouWatched.rows(source, profile, exclude + forYou.map { it.item.ratingKey }, minScore)
        HomeRecommendations(forYou, because = because)
    }

    fun invalidate() {
        cached.clear()
    }
}
