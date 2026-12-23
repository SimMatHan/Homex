package dk.simon.plexhome.domain

enum class MediaType { MOVIE, SHOW, SEASON, EPISODE, OTHER }

enum class LibraryType { MOVIE, SHOW, OTHER }

data class Library(
    val id: String,
    val title: String,
    val type: LibraryType,
)

/**
 * App-level view of a Plex item. Image fields hold server-relative paths
 * (e.g. `/library/metadata/1/thumb/123`); turn them into URLs with [dk.simon.plexhome.data.pms.ImageUrls].
 */
data class MediaItem(
    val ratingKey: String,
    val type: MediaType,
    /** Main title: movie/show title, or the show title for seasons and episodes. */
    val title: String,
    /** Episode or season title, e.g. "Pilot" or "Sæson 2". */
    val episodeTitle: String? = null,
    val year: Int? = null,
    val summary: String? = null,
    val tagline: String? = null,
    val contentRating: String? = null,
    val audienceRating: Double? = null,
    /** The score shown to the user: IMDb when the server has it, otherwise TMDB. */
    val externalRating: ExternalRating? = null,
    /** Rotten Tomatoes critics, 0–100 %, when known. */
    val criticScore: Int? = null,
    val genres: List<String> = emptyList(),
    val directors: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    /** Portrait poster (show poster for seasons/episodes). */
    val posterPath: String? = null,
    /** 16:9 still: episode thumbnail, otherwise backdrop. */
    val landscapePath: String? = null,
    /** Full-screen backdrop. */
    val backdropPath: String? = null,
    /** Transparent title logo (Plex "clearLogo"), when the server has one. */
    val logoPath: String? = null,
    val durationMillis: Long? = null,
    val viewOffsetMillis: Long? = null,
    val viewCount: Int = 0,
    val lastViewedAt: Long? = null,
    val addedAt: Long? = null,
    /** Show for seasons/episodes; the item itself for shows. */
    val showRatingKey: String? = null,
    val seasonRatingKey: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val leafCount: Int? = null,
    val viewedLeafCount: Int? = null,
    /** External ids such as `imdb://tt0133093` and `tmdb://603`. */
    val guids: List<String> = emptyList(),
    val librarySectionId: Int? = null,
    /** For shows loaded with includeOnDeck: the next episode to watch. */
    val onDeck: MediaItem? = null,
) {
    /** 0..1 while partially watched, otherwise null. */
    val progress: Float?
        get() {
            val offset = viewOffsetMillis ?: return null
            val duration = durationMillis ?: return null
            if (offset <= 0 || duration <= 0) return null
            return (offset.toFloat() / duration).coerceIn(0f, 1f)
        }

    val isWatched: Boolean
        get() = when (type) {
            MediaType.SHOW, MediaType.SEASON ->
                leafCount != null && leafCount > 0 && viewedLeafCount == leafCount
            else -> viewCount > 0 && progress == null
        }

    /** "S2 · E12" for episodes, null otherwise. */
    val episodeLabel: String?
        get() = if (type == MediaType.EPISODE && seasonNumber != null && episodeNumber != null) {
            "S$seasonNumber · E$episodeNumber"
        } else {
            null
        }
}

data class Season(
    val ratingKey: String,
    val number: Int,
    val title: String,
    val episodeCount: Int,
    val watchedCount: Int,
    val posterPath: String?,
)

enum class RatingSource(val label: String) { IMDB("IMDb"), TMDB("TMDB") }

/** A public score out of 10, e.g. IMDb 8.9. */
data class ExternalRating(val source: RatingSource, val value: Double)
