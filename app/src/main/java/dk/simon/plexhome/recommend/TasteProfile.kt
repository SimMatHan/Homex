package dk.simon.plexhome.recommend

import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import kotlin.math.pow

/** A watched title and how much it counts towards the profile. */
data class WeightedTitle(val item: MediaItem, val weight: Double) {
    val genres: List<String> = Genres.canonical(item.genres)
}

/**
 * What the user likes, as normalised weights (0..1) per genre, director, actor and decade,
 * built from watch history. Recent and finished titles count most.
 */
data class TasteProfile(
    val genres: Map<String, Double>,
    val directors: Map<String, Double>,
    val actors: Map<String, Double>,
    val decades: Map<Int, Double>,
    val sources: List<WeightedTitle>,
) {
    val isEmpty: Boolean get() = sources.isEmpty()

    companion object {
        const val HALF_LIFE_DAYS = 60.0

        /**
         * @param nowSeconds Unix time in seconds (Plex's lastViewedAt is in seconds).
         */
        fun build(watched: List<MediaItem>, nowSeconds: Long): TasteProfile {
            val sources = watched
                .distinctBy { it.ratingKey }
                .map { WeightedTitle(it, weight(it, nowSeconds)) }
                .filter { it.weight > 0.0 }

            val genres = HashMap<String, Double>()
            val directors = HashMap<String, Double>()
            val actors = HashMap<String, Double>()
            val decades = HashMap<Int, Double>()
            for (source in sources) {
                source.genres.forEach { genres.merge(it, source.weight, Double::plus) }
                source.item.directors.forEach { directors.merge(it, source.weight, Double::plus) }
                source.item.cast.take(3).forEach { actors.merge(it, source.weight, Double::plus) }
                source.item.year?.let { decades.merge(it / 10 * 10, source.weight, Double::plus) }
            }
            return TasteProfile(genres.normalised(), directors.normalised(), actors.normalised(), decades.normalised(), sources)
        }

        /** recency (half-life 60 days) × completion. */
        internal fun weight(item: MediaItem, nowSeconds: Long): Double {
            val ageDays = item.lastViewedAt?.let { ((nowSeconds - it).coerceAtLeast(0)) / 86_400.0 } ?: 365.0
            val recency = 0.5.pow(ageDays / HALF_LIFE_DAYS)
            val completion = when (item.type) {
                MediaType.SHOW -> {
                    val total = item.leafCount ?: 0
                    val seen = item.viewedLeafCount ?: 0
                    if (total <= 0) 0.5 else (seen.toDouble() / total).coerceIn(0.2, 1.0)
                }
                else -> when {
                    item.progress != null -> 0.5 // started, not finished
                    item.viewCount > 0 -> 1.0
                    else -> 0.0
                }
            }
            return recency * completion
        }

        private fun <K> Map<K, Double>.normalised(): Map<K, Double> {
            val max = values.maxOrNull() ?: return emptyMap()
            if (max <= 0.0) return emptyMap()
            return mapValues { it.value / max }
        }
    }
}
