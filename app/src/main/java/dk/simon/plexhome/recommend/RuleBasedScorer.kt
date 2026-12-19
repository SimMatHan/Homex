package dk.simon.plexhome.recommend

import dk.simon.plexhome.domain.MediaItem

data class Recommendation(
    val item: MediaItem,
    val score: Double,
    /** Short Danish reason shown on the card, e.g. "Fordi du så Severance". */
    val reason: String,
    /** Small badge on the poster, e.g. "TOP 3" or "HBO Max"; null for taste-only picks. */
    val badge: String? = null,
    /** Rank in Netflix's Danish Top 10, when the title is in it. */
    val top10Rank: Int? = null,
    /** "92 % match": how well the title fits the taste profile, relative to the row. */
    val match: Int? = null,
    /** Streaming service the title is popular on, for the card's service tag. */
    val service: String? = null,
)

/**
 * Scores unwatched candidates against a [TasteProfile]. Pure function of its inputs, so it can be
 * unit tested with recorded fixtures.
 */
object RuleBasedScorer {

    // Weights add up to 1.0.
    private const val GENRE = 0.45
    private const val DIRECTOR = 0.15
    private const val ACTOR = 0.15
    private const val DECADE = 0.10
    private const val RATING = 0.15

    const val MAX_SAME_GENRE_IN_A_ROW = 3
    private const val REASON_REPEAT_PENALTY = 0.8

    fun rank(candidates: List<MediaItem>, profile: TasteProfile, limit: Int = 20): List<Recommendation> {
        val scored = candidates
            .distinctBy { it.ratingKey }
            .map { candidate -> Recommendation(candidate, score(candidate, profile), "") }
            .sortedByDescending { it.score }
        // Reasons are assigned in display order so they can be varied across the row.
        val uses = HashMap<String, Int>()
        return diversify(scored, limit).map { it.copy(reason = reason(it.item, profile, uses)) }
    }

    internal fun score(c: MediaItem, p: TasteProfile): Double {
        val genres = Genres.canonical(c.genres)
        // Average match over the candidate's genres, so one-genre titles are not penalised.
        val genreScore = if (genres.isEmpty()) 0.0 else genres.sumOf { p.genres[it] ?: 0.0 } / genres.size
        val directorScore = c.directors.maxOfOrNull { p.directors[it] ?: 0.0 } ?: 0.0
        val actorScore = c.cast.take(3).maxOfOrNull { p.actors[it] ?: 0.0 } ?: 0.0
        val decadeScore = c.year?.let { p.decades[it / 10 * 10] } ?: 0.0
        val ratingScore = ((c.audienceRating ?: 6.0) / 10.0).coerceIn(0.0, 1.0)
        return GENRE * genreScore + DIRECTOR * directorScore + ACTOR * actorScore +
            DECADE * decadeScore + RATING * ratingScore
    }

    /**
     * "Fordi du så X" for the watched title that resembles the candidate most. A title that has
     * already explained other cards in the row counts a bit less each time ([uses]), so one
     * heavily watched show does not explain everything.
     */
    internal fun reason(c: MediaItem, p: TasteProfile, uses: MutableMap<String, Int> = HashMap()): String {
        val genres = Genres.canonical(c.genres).toSet()
        val best = p.sources
            .map { source ->
                val similarity = source.genres.count { it in genres } +
                    2.0 * source.item.directors.count { it in c.directors } +
                    1.5 * source.item.cast.take(3).count { it in c.cast }
                val repeatPenalty = 1.0 + REASON_REPEAT_PENALTY * (uses[source.item.ratingKey] ?: 0)
                source to similarity * source.weight / repeatPenalty
            }
            .filter { it.second > 0.0 }
            .maxByOrNull { it.second }
            ?.first
        best?.let { uses.merge(it.item.ratingKey, 1, Int::plus) }
        return when {
            best != null -> "Fordi du så ${best.item.title}"
            (c.audienceRating ?: 0.0) >= 7.5 -> "Højt bedømt (${"%.1f".format(c.audienceRating)})"
            else -> "Nyt i biblioteket"
        }
    }

    /**
     * Keeps the order by score but never puts more than [MAX_SAME_GENRE_IN_A_ROW] titles with the
     * same main genre next to each other; skipped titles are used as soon as they fit.
     */
    internal fun diversify(sorted: List<Recommendation>, limit: Int): List<Recommendation> {
        val result = mutableListOf<Recommendation>()
        val pending = sorted.toMutableList()
        while (result.size < limit && pending.isNotEmpty()) {
            val lastGenres = result.takeLast(MAX_SAME_GENRE_IN_A_ROW).map { mainGenre(it.item) }
            val streak = lastGenres.size == MAX_SAME_GENRE_IN_A_ROW && lastGenres.distinct().size == 1
            val next = if (streak) pending.firstOrNull { mainGenre(it.item) != lastGenres.first() } else pending.first()
            if (next == null) break // only the same genre is left
            result += next
            pending.remove(next)
        }
        return result
    }

    private fun mainGenre(item: MediaItem): String? = item.genres.firstOrNull()?.let(Genres::canonical)
}
