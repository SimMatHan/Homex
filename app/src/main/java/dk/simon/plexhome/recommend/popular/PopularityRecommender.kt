package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.recommend.Recommendation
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
    private var cached: Pair<Long, List<Recommendation>>? = null

    override suspend fun recommend(limit: Int): List<Recommendation> = mutex.withLock {
        cached?.let { (at, recs) -> if (clock() - at < cacheMillis) return recs.take(limit) }
        val started = clock()
        val result = compute(limit)
        PlexLog.i("Popular recommendations: ${result.size} in ${clock() - started} ms")
        cached = clock() to result
        result
    }

    fun invalidate() {
        cached = null
    }

    private suspend fun compute(limit: Int): List<Recommendation> = coroutineScope {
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
        val ranked = rank(matched.filterNot { it.item.ratingKey in skip || it.item.alreadySeen() }, profile, limit)

        if (ranked.size >= limit || fallback == null) return@coroutineScope ranked.take(limit)
        val taken = ranked.map { it.item.ratingKey }.toSet()
        val topUp = fallback.recommend(limit * 2).filterNot { it.item.ratingKey in taken }
        ranked + topUp.take(limit - ranked.size)
    }

    companion object {
        private const val POPULARITY = 0.55
        private const val TASTE = 0.45

        /** Top 10 lists are a stronger signal than "popular on service X". */
        private fun sourceWeight(source: PopularSource) = when (source) {
            PopularSource.NETFLIX_TOP10 -> 1.0
            PopularSource.TRENDING -> 0.75
            else -> 0.85
        }

        /** 1.0 for rank 1, falling linearly to 0.3 at rank 20+. */
        private fun rankScore(rank: Int) = (1.0 - (rank - 1) * (0.7 / 19)).coerceIn(0.3, 1.0)

        internal fun popularity(titles: List<PopularTitle>): Double {
            val best = titles.maxOf { sourceWeight(it.source) * rankScore(it.rank) }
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

            return RuleBasedScorer.diversify(scored, limit).map { rec ->
                val best = byItem.getValue(rec.item.ratingKey).map { it.popular }
                    .maxBy { sourceWeight(it.source) * rankScore(it.rank) }
                val tasteReason = if (profile.isEmpty) null else RuleBasedScorer.reason(rec.item, profile, uses)
                val similar = tasteReason?.removePrefix("Fordi du så ")?.takeIf { it != tasteReason }
                val top10 = byItem.getValue(rec.item.ratingKey).map { it.popular }
                    .filter { it.source == PopularSource.NETFLIX_TOP10 }.minOfOrNull { it.rank }
                rec.copy(
                    reason = best.reason + (similar?.let { " · minder om $it" } ?: ""),
                    badge = if (best.source == PopularSource.NETFLIX_TOP10) "TOP ${best.rank}" else best.source.label,
                    top10Rank = top10,
                )
            }
        }

        /** Finished movies and fully watched shows are not worth recommending. */
        private fun MediaItem.alreadySeen(): Boolean = when (type) {
            MediaType.MOVIE -> viewCount > 0 && progress == null
            MediaType.SHOW -> (viewedLeafCount ?: 0) > 0
            else -> false
        }
    }
}
