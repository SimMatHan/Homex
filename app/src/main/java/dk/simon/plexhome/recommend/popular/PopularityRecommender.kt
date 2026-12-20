package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.recommend.BecauseYouWatched
import dk.simon.plexhome.recommend.HomeRecommendations
import dk.simon.plexhome.recommend.Recommendation
import dk.simon.plexhome.recommend.ServiceShelf
import dk.simon.plexhome.recommend.ratingText
import dk.simon.plexhome.recommend.withMatch
import dk.simon.plexhome.recommend.meetsScore
import dk.simon.plexhome.recommend.RecommendationSource
import dk.simon.plexhome.recommend.Recommender
import dk.simon.plexhome.recommend.RuleBasedScorer
import dk.simon.plexhome.recommend.TasteProfile
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A named list of popular titles (Netflix Top 10, "popular on HBO Max in DK", …). */
fun interface PopularList {
    suspend fun fetch(): List<PopularTitle>
}

/**
 * "Til dig" v2: what is popular on the streaming services in Denmark *and* on the Plex server,
 * ordered by popularity (55 %) and the user's own taste (45 %). Topped up with the purely
 * taste-based recommendations when too few popular titles are on the server.
 */
class PopularityRecommender(
    private val lists: List<PopularList>,
    private val matcher: LibraryMatcher,
    private val history: RecommendationSource,
    private val fallback: Recommender?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val cacheMillis: Long = 12 * 60 * 60 * 1000L,
) : Recommender {

    private val mutex = Mutex()
    /** Per minimum score, so changing the setting does not wipe the other result. */
    private val cached = HashMap<Double?, Pair<Long, HomeRecommendations>>()

    override suspend fun recommend(limit: Int, minScore: Double?): List<Recommendation> = home(limit, minScore).forYou.take(limit)

    override suspend fun home(limit: Int, minScore: Double?): HomeRecommendations = mutex.withLock {
        cached[minScore]?.let { (at, recs) -> if (clock() - at < cacheMillis) return recs }
        val started = clock()
        val result = compute(limit, minScore)
        PlexLog.i(
            "Popular recommendations: ${result.forYou.size} for you, ${result.shelves.size} service shelves, " +
                "${result.because.size} because-rows in ${clock() - started} ms",
        )
        cached[minScore] = clock() to result
        result
    }

    fun invalidate() {
        cached.clear()
    }

    private suspend fun compute(limit: Int, minScore: Double?): HomeRecommendations = coroutineScope {
        val popularAsync = lists.map { list -> async { runCatching { list.fetch() }.getOrDefault(emptyList()) } }
        val watchedAsync = async {
            history.libraries().flatMap { runCatching { history.watched(it) }.getOrDefault(emptyList()) }
        }
        val inProgress = runCatching { history.inProgress() }.getOrDefault(emptyList())
        val popular = popularAsync.awaitAll().flatten()
        val watched = watchedAsync.await()

        val profile = TasteProfile.build(watched + inProgress.filter { it.type == MediaType.MOVIE }, clock() / 1000)
        val matched = matcher.match(popular)
        PlexLog.i("Popular: ${popular.size} titles from ${lists.size} lists, ${matched.size} on the server")

        val skip = buildSet {
            watched.forEach { add(it.ratingKey) }
            inProgress.forEach { add(it.ratingKey); it.showRatingKey?.let(::add) }
        }
        val fresh = matched.filterNot { it.item.ratingKey in skip || it.item.alreadySeen() }
            .filter { it.item.meetsScore(minScore) }
        val ranked = rank(fresh, profile, limit)
        val becauseAsync = async { BecauseYouWatched.rows(history, profile, skip, minScore) }
        val shelves = shelves(fresh, profile)

        val forYou = if (ranked.size >= limit || fallback == null) {
            ranked.take(limit)
        } else {
            val taken = ranked.map { it.item.ratingKey }.toSet()
            val topUp = fallback.recommend(limit * 2, minScore).filterNot { it.item.ratingKey in taken }
            ranked + topUp.take(limit - ranked.size)
        }
        HomeRecommendations(forYou, shelves, becauseAsync.await())
    }

    companion object {
        private const val POPULARITY = 0.55
        private const val TASTE = 0.45

        /** Top 10 lists are a stronger signal than "popular on service X". */
        private fun sourceWeight(title: PopularTitle) = when {
            title.source == PopularSource.NETFLIX_TOP10 -> 1.0
            title.source == PopularSource.TRENDING -> 0.75
            title.kind == PopularKind.ALL_TIME -> 0.6 // classics: good, but not "popular now"
            else -> 0.85
        }

        /** 1.0 for rank 1, falling linearly to 0.3 at rank 20+. */
        private fun rankScore(rank: Int) = (1.0 - (rank - 1) * (0.7 / 19)).coerceIn(0.3, 1.0)

        internal fun popularity(titles: List<PopularTitle>): Double {
            val best = titles.maxOf { sourceWeight(it) * rankScore(it.rank) }
            // Popular on several services at once counts a little extra.
            val extraSources = titles.map { it.source }.distinct().size - 1
            return (best + 0.1 * extraSources).coerceAtMost(1.2)
        }

        internal fun rank(matched: List<MatchedTitle>, profile: TasteProfile, limit: Int): List<Recommendation> {
            val byItem = matched.groupBy { it.item.ratingKey }
            val uses = HashMap<String, Int>()
            val scored = byItem.values.map { group ->
                val item = group.first().item
                val popularTitles = group.map { it.popular }
                val taste = if (profile.isEmpty) 0.0 else RuleBasedScorer.score(item, profile)
                Recommendation(item, POPULARITY * popularity(popularTitles) + TASTE * taste, "")
            }.sortedByDescending { it.score }

            return withMatch(RuleBasedScorer.diversify(scored, limit), profile).map { rec ->
                val best = byItem.getValue(rec.item.ratingKey).map { it.popular }
                    .maxBy { sourceWeight(it) * rankScore(it.rank) }
                val tasteReason = if (profile.isEmpty) null else RuleBasedScorer.reason(rec.item, profile, uses)
                val similar = tasteReason?.removePrefix("Fordi du så ")?.takeIf { it != tasteReason }
                val top10 = byItem.getValue(rec.item.ratingKey).map { it.popular }
                    .filter { it.source == PopularSource.NETFLIX_TOP10 }.minOfOrNull { it.rank }
                rec.copy(
                    reason = best.reason + (similar?.let { " · minder om $it" } ?: ""),
                    badge = if (best.source == PopularSource.NETFLIX_TOP10) "TOP ${best.rank}" else best.source.label,
                    top10Rank = top10,
                    service = best.source.service?.label,
                )
            }
        }

        const val SHELF_SIZE = 16
        const val MIN_SHELF = 5

        /** NOW lists are "popular right now"; ALL_TIME lists are the catalogue's best rated. */
        private fun kindWeight(title: PopularTitle) = when {
            title.source == PopularSource.NETFLIX_TOP10 -> 1.1
            title.kind == PopularKind.ALL_TIME -> 0.8
            else -> 1.0
        }

        /**
         * "Det bedste fra <service>": per service, its popular-now and best-rated titles that the
         * server has, ordered by popularity (65 %) and taste (35 %). Shelves with fewer than
         * [MIN_SHELF] titles are left out; the fullest shelves come first.
         */
        internal fun shelves(matched: List<MatchedTitle>, profile: TasteProfile): List<ServiceShelf> =
            matched
                .groupBy { it.popular.source.service }
                .mapNotNull { (service, titles) ->
                    if (service == null) return@mapNotNull null
                    val entries = titles.groupBy { it.item.ratingKey }.values.map { group ->
                        val item = group.first().item
                        val best = group.map { it.popular }.maxBy { kindWeight(it) * rankScore(it.rank) }
                        val taste = if (profile.isEmpty) 0.0 else RuleBasedScorer.score(item, profile)
                        Recommendation(
                            item = item,
                            score = 0.65 * kindWeight(best) * rankScore(best.rank) + 0.35 * taste,
                            reason = shelfCaption(best, item),
                            top10Rank = group.map { it.popular }.filter { it.source == PopularSource.NETFLIX_TOP10 }.minOfOrNull { it.rank },
                            service = service.label,
                        )
                    }.sortedByDescending { it.score }.take(SHELF_SIZE)
                    entries.takeIf { it.size >= MIN_SHELF }?.let { ServiceShelf(service, withMatch(it, profile)) }
                }
                .sortedWith(compareByDescending<ServiceShelf> { it.entries.size }.thenBy { it.service.ordinal })

        internal fun shelfCaption(best: PopularTitle, item: MediaItem): String = when {
            // Netflix has separate Top 10s for films and series, so "Nr. 5" needs to say which.
            best.source == PopularSource.NETFLIX_TOP10 ->
                "Nr. ${best.rank} blandt " + if (best.type == PopularType.MOVIE) "film" else "serier"
            best.kind == PopularKind.ALL_TIME -> "Topbedømt" // the score itself is on the poster
            else -> "Populær lige nu"
        }

        /** Finished movies and fully watched shows are not worth recommending. */
        private fun MediaItem.alreadySeen(): Boolean = when (type) {
            MediaType.MOVIE -> viewCount > 0 && progress == null
            MediaType.SHOW -> (viewedLeafCount ?: 0) > 0
            else -> false
        }
    }
}
