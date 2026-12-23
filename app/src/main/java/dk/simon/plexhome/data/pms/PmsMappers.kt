package dk.simon.plexhome.data.pms

import dk.simon.plexhome.data.model.DirectoryDto
import dk.simon.plexhome.data.model.MetadataDto
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.domain.Season
import dk.simon.plexhome.domain.ExternalRating
import dk.simon.plexhome.domain.RatingSource
import kotlin.math.roundToInt

internal fun DirectoryDto.toLibrary(): Library = Library(
    id = key,
    title = title,
    type = when (type) {
        "movie" -> LibraryType.MOVIE
        "show" -> LibraryType.SHOW
        else -> LibraryType.OTHER
    },
)

internal fun MetadataDto.toMediaItem(): MediaItem {
    val mediaType = when (type) {
        "movie" -> MediaType.MOVIE
        "show" -> MediaType.SHOW
        "season" -> MediaType.SEASON
        "episode" -> MediaType.EPISODE
        else -> MediaType.OTHER
    }
    return MediaItem(
        ratingKey = ratingKey,
        type = mediaType,
        title = when (mediaType) {
            MediaType.EPISODE -> grandparentTitle ?: title
            MediaType.SEASON -> parentTitle ?: title
            else -> title
        },
        episodeTitle = when (mediaType) {
            MediaType.EPISODE, MediaType.SEASON -> title
            else -> null
        },
        year = year,
        summary = summary?.takeIf { it.isNotBlank() },
        tagline = tagline,
        contentRating = contentRating,
        audienceRating = audienceRating,
        externalRating = externalRating(),
        criticScore = ratings
            .firstOrNull { it.image.startsWith("rottentomatoes://") && it.type == "critic" }
            ?.value?.let { (it * 10).roundToInt().coerceIn(0, 100) },
        genres = genres.map { it.tag },
        directors = directors.map { it.tag },
        cast = roles.take(3).map { it.tag },
        posterPath = when (mediaType) {
            MediaType.EPISODE -> grandparentThumb ?: parentThumb ?: thumb
            MediaType.SEASON -> thumb ?: parentThumb
            else -> thumb
        },
        landscapePath = when (mediaType) {
            MediaType.EPISODE -> thumb ?: art ?: grandparentArt
            else -> art
        },
        backdropPath = art ?: grandparentArt,
        logoPath = images.firstOrNull { it.type == "clearLogo" }?.url,
        durationMillis = duration ?: media.firstOrNull()?.duration,
        viewOffsetMillis = viewOffset,
        viewCount = viewCount ?: 0,
        lastViewedAt = lastViewedAt,
        addedAt = addedAt,
        showRatingKey = when (mediaType) {
            MediaType.EPISODE -> grandparentRatingKey
            MediaType.SEASON -> parentRatingKey
            MediaType.SHOW -> ratingKey
            else -> null
        },
        seasonRatingKey = when (mediaType) {
            MediaType.EPISODE -> parentRatingKey
            MediaType.SEASON -> ratingKey
            else -> null
        },
        seasonNumber = when (mediaType) {
            MediaType.EPISODE -> parentIndex
            MediaType.SEASON -> index
            else -> null
        },
        episodeNumber = if (mediaType == MediaType.EPISODE) index else null,
        leafCount = leafCount,
        viewedLeafCount = viewedLeafCount,
        guids = guids.map { it.id },
        librarySectionId = librarySectionID,
        onDeck = onDeck?.metadata?.toMediaItem(),
    )
}

internal fun MetadataDto.toSeason(): Season = Season(
    ratingKey = ratingKey,
    number = index ?: 0,
    title = title,
    episodeCount = leafCount ?: 0,
    watchedCount = viewedLeafCount ?: 0,
    posterPath = thumb ?: parentThumb,
)

/**
 * IMDb from the full `Rating` list (shows have IMDb there even when their library agent's own
 * score is TMDB), else the list score with its source (`audienceRatingImage`): verified on the
 * server, movies carry IMDb and shows TMDB.
 */
internal fun MetadataDto.externalRating(): ExternalRating? {
    ratings.firstOrNull { it.image.startsWith("imdb://") && it.value != null }
        ?.let { return ExternalRating(RatingSource.IMDB, it.value!!) }
    val value = audienceRating?.takeIf { it > 0.0 } ?: return null
    return when {
        audienceRatingImage?.startsWith("imdb://") == true -> ExternalRating(RatingSource.IMDB, value)
        audienceRatingImage?.startsWith("themoviedb://") == true -> ExternalRating(RatingSource.TMDB, value)
        else -> ratings.firstOrNull { it.image.startsWith("themoviedb://") && it.value != null }
            ?.let { ExternalRating(RatingSource.TMDB, it.value!!) }
    }
}
