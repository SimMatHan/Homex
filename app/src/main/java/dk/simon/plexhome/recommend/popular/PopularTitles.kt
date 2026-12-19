package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.domain.MediaType
import kotlinx.serialization.Serializable

/** Where a title is popular. Labels are shown on the cards. */
@Serializable
enum class PopularSource(val label: String) {
    NETFLIX_TOP10("Netflix Top 10"),
    NETFLIX("Netflix"),
    PRIME("Prime Video"),
    HBO("HBO Max"),
    VIAPLAY("Viaplay"),
    TV2_PLAY("TV 2 Play"),
    DR_TV("DRTV"),
    TRENDING("Trending i Danmark"),
    ;

    /** The streaming service a source belongs to (Netflix Top 10 is Netflix). Null for TRENDING. */
    val service: PopularSource?
        get() = when (this) {
            NETFLIX_TOP10 -> NETFLIX
            TRENDING -> null
            else -> this
        }
}

/** "Popular right now" (recent releases) or "best rated of all time" on a service. */
@Serializable
enum class PopularKind { NOW, ALL_TIME }

/** A title that is popular somewhere, before we know whether the Plex server has it. */
@Serializable
data class PopularTitle(
    val title: String,
    val type: PopularType,
    val source: PopularSource,
    /** 1 = most popular in its list. */
    val rank: Int,
    val tmdbId: Long? = null,
    val year: Int? = null,
    /** Defaults to NOW so list caches written before this field existed still load. */
    val kind: PopularKind = PopularKind.NOW,
) {
    /** Short Danish reason for a 100 dp card, e.g. "Nr. 2 på Netflix" or "Populær på HBO Max". */
    val reason: String
        get() = when (source) {
            PopularSource.NETFLIX_TOP10 -> "Nr. $rank på Netflix"
            PopularSource.TRENDING -> "Trender i Danmark"
            else -> if (kind == PopularKind.ALL_TIME) "Topbedømt på ${source.label}" else "Populær på ${source.label}"
        }
}

@Serializable
enum class PopularType {
    MOVIE, SHOW;

    val mediaType: MediaType get() = if (this == MOVIE) MediaType.MOVIE else MediaType.SHOW
    /** Plex metadata provider type code. */
    val plexType: Int get() = if (this == MOVIE) 1 else 2
}
