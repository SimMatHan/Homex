package dk.simon.plexhome.recommend

import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.recommend.popular.PopularSource
import kotlin.math.roundToInt

/** Everything the recommenders put on Hjem. */
data class HomeRecommendations(
    /** "Til dig". */
    val forYou: List<Recommendation>,
    /** "Det bedste fra Netflix / HBO Max / …" – only titles that are on the server. */
    val shelves: List<ServiceShelf> = emptyList(),
    /** "Fordi du så X" rows. */
    val because: List<BecauseRow> = emptyList(),
)

/** One streaming service's best titles that the Plex server has. The reason is the card caption. */
data class ServiceShelf(val service: PopularSource, val entries: List<Recommendation>)

/** Titles similar to one the user watched recently ([anchor]). */
data class BecauseRow(val anchor: MediaItem, val entries: List<Recommendation>)

/**
 * "Fordi du så X": Plex's own similar-titles hub for the user's most important recent titles,
 * re-ranked by the taste profile. One show and one movie when possible.
 */
object BecauseYouWatched {

    const val ROWS = 2
    const val PER_ROW = 14
    const val MIN_PER_ROW = 4

    suspend fun rows(
        source: RecommendationSource,
        profile: TasteProfile,
        exclude: Set<String>,
        minScore: Double? = null,
    ): List<BecauseRow> {
        val anchors = anchors(profile)
        val used = HashSet<String>()
        return anchors.mapNotNull { anchor ->
            val similar = runCatching { source.related(anchor) }.getOrDefault(emptyList())
            val entries = rank(anchor, similar.filter { it.meetsScore(minScore) }, profile, exclude + used)
            entries.forEach { used += it.item.ratingKey }
            entries.takeIf { it.size >= MIN_PER_ROW }?.let { BecauseRow(anchor, it) }
        }
    }

    /** The best-weighted show and movie (recent and finished), else the two best titles. */
    internal fun anchors(profile: TasteProfile): List<MediaItem> {
        val sorted = profile.sources.sortedByDescending { it.weight }.map { it.item }
        val show = sorted.firstOrNull { it.type == MediaType.SHOW }
        val movie = sorted.firstOrNull { it.type == MediaType.MOVIE }
        val picks = listOfNotNull(show, movie)
        return (picks + sorted).distinctBy { it.ratingKey }.take(ROWS)
    }

    internal fun rank(
        anchor: MediaItem,
        similar: List<MediaItem>,
        profile: TasteProfile,
        exclude: Set<String>,
    ): List<Recommendation> {
        val candidates = similar
            .distinctBy { it.ratingKey }
            .filterNot { it.ratingKey == anchor.ratingKey || it.ratingKey in exclude || it.isSeen() }
        val n = candidates.size.coerceAtLeast(1)
        val scored = candidates.mapIndexed { index, item ->
            // Plex's own order is a good similarity signal; taste decides between close ones.
            val plexOrder = 1.0 - index.toDouble() / n
            val taste = if (profile.isEmpty) 0.0 else RuleBasedScorer.score(item, profile)
            Recommendation(item, 0.5 * plexOrder + 0.5 * taste, caption(anchor, item))
        }.sortedByDescending { it.score }.take(PER_ROW)
        return withMatch(scored, profile)
    }

    /** "Også med Zach Woods", "Også komedie", or nothing (the score is on the poster). */
    internal fun caption(anchor: MediaItem, item: MediaItem): String {
        item.cast.take(4).firstOrNull { it in anchor.cast.take(6) }?.let { return "Også med $it" }
        item.directors.firstOrNull { it in anchor.directors }?.let { return "Samme instruktør" }
        val shared = Genres.canonical(item.genres).firstOrNull { it in Genres.canonical(anchor.genres) }
        if (shared != null) return "Også " + Genres.danishLabel(shared, shared).lowercase()
        return ""
    }

    private fun MediaItem.isSeen(): Boolean = viewCount > 0 || (viewedLeafCount ?: 0) > 0 || progress != null
}

/**
 * Adds "NN % match" to recommendations that came from the taste profile: the best fit in the
 * row gets 98 %, the rest scale down to ~60 %. Without a profile there is no match figure.
 */
fun withMatch(recs: List<Recommendation>, profile: TasteProfile): List<Recommendation> {
    if (profile.isEmpty || recs.isEmpty()) return recs
    val tastes = recs.associate { it.item.ratingKey to RuleBasedScorer.score(it.item, profile) }
    val best = tastes.values.max().takeIf { it > 0.0 } ?: return recs
    return recs.map { rec ->
        val relative = (tastes.getValue(rec.item.ratingKey) / best).coerceIn(0.0, 1.0)
        rec.copy(match = (60 + 38 * relative).roundToInt())
    }
}

/** 8.4 → "8,4" (Danish decimal comma). */
fun ratingText(rating: Double): String = String.format(java.util.Locale.forLanguageTag("da-DK"), "%.1f", rating)

/**
 * The "minimum score" setting: only titles whose IMDb score (TMDB when the server has no IMDb
 * score for it) is at least [minScore]. Unrated titles are left out while a minimum is set; that
 * also drops most TV programmes (talk, reality, news), which rarely have a score. null = all.
 */
fun MediaItem.meetsScore(minScore: Double?): Boolean {
    if (minScore == null) return true
    val score = externalRating?.value ?: return false
    return score >= minScore - 1e-9
}
