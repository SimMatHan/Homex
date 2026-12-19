package dk.simon.plexhome.data.pms

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.domain.Season
import dk.simon.plexhome.playback.internal.PlaybackInfo
import dk.simon.plexhome.playback.internal.toPlaybackInfo
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Creates (and caches) a [PmsApi] bound to the currently selected server connection. */
class PmsApiProvider(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {
    private var cached: Pair<String, PmsApi>? = null

    @Synchronized
    fun forServer(server: ServerConfig): PmsApi {
        cached?.let { (uri, api) -> if (uri == server.uri) return api }
        val api = Retrofit.Builder()
            .baseUrl(server.uri.trimEnd('/') + "/")
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PmsApi::class.java)
        cached = server.uri to api
        return api
    }
}

/** Library browsing for the home and detail screens. */
class LibraryRepository(private val api: PmsApi) {

    suspend fun continueWatching(limit: Int = 30): List<MediaItem> = try {
        api.continueWatching(limit).mediaContainer.hubs.flatMap { it.metadata }.map { it.toMediaItem() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PlexLog.w("hubs/continueWatching failed, falling back to library/onDeck", e)
        api.onDeck(limit).mediaContainer.metadata.map { it.toMediaItem() }
    }

    suspend fun recentlyAdded(limit: Int = 30): List<MediaItem> =
        api.recentlyAdded(size = limit).mediaContainer.metadata.map { it.toMediaItem() }

    /** Movie and show libraries only (music/photos are out of scope). */
    suspend fun libraries(): List<Library> =
        api.sections().mediaContainer.directories
            .filter { it.hidden != 1 }
            .map { it.toLibrary() }
            .filter { it.type != LibraryType.OTHER }

    suspend fun libraryItems(libraryId: String, start: Int = 0, size: Int = 30): Page<MediaItem> {
        val container = api.sectionItems(libraryId, start = start, size = size).mediaContainer
        return Page(
            items = container.metadata.map { it.toMediaItem() },
            start = container.offset ?: start,
            totalSize = container.totalSize ?: container.size,
        )
    }

    suspend fun filteredItems(libraryId: String, filters: Map<String, String>, size: Int): List<MediaItem> =
        api.filteredSectionItems(libraryId, filters, size = size).mediaContainer.metadata.map { it.toMediaItem() }

    /** Full metadata; shows include the next episode to watch as [MediaItem.onDeck]. */
    suspend fun removeFromContinueWatching(ratingKey: String) {
        api.removeFromContinueWatching(ratingKey).close()
    }

    /** Marks a movie or episode as watched (the next episode then shows up in "Fortsæt med at se"). */
    suspend fun markWatched(ratingKey: String) {
        api.scrobble(ratingKey).close()
    }

    /** Plex's similar titles ("Related Movies/Shows" hubs only, not "More with actor"). */
    suspend fun related(ratingKey: String, count: Int = 24): List<MediaItem> =
        api.related(ratingKey, count).mediaContainer.hubs
            .filter { it.hubIdentifier?.endsWith(".similar") == true }
            .flatMap { it.metadata }
            .map { it.toMediaItem() }

    suspend fun item(ratingKey: String): MediaItem? =
        // includeOnDeck is ignored for non-shows (verified: identical movie response).
        api.metadata(ratingKey, includeOnDeck = 1).mediaContainer.metadata.firstOrNull()?.toMediaItem()

    /** Streams, part key and markers for the internal player. */
    suspend fun playbackInfo(ratingKey: String): PlaybackInfo? =
        api.playbackMetadata(ratingKey).mediaContainer.metadata.firstOrNull()?.toPlaybackInfo()

    /** The episode after [episode]: next in its season, else the first of the next season. */
    suspend fun episodeAfter(episode: MediaItem): MediaItem? {
        val seasonKey = episode.seasonRatingKey ?: return null
        val inSeason = episodes(seasonKey)
        val index = inSeason.indexOfFirst { it.ratingKey == episode.ratingKey }
        if (index >= 0 && index + 1 < inSeason.size) return inSeason[index + 1]
        val showKey = episode.showRatingKey ?: return null
        val current = episode.seasonNumber ?: return null
        val nextSeason = seasons(showKey).filter { it.number > current }.minByOrNull { it.number } ?: return null
        return episodes(nextSeason.ratingKey).firstOrNull()
    }

    suspend fun seasons(showRatingKey: String): List<Season> =
        api.children(showRatingKey).mediaContainer.metadata
            .filter { it.type == "season" }
            .map { it.toSeason() }

    suspend fun episodes(seasonRatingKey: String): List<MediaItem> =
        api.children(seasonRatingKey).mediaContainer.metadata
            .filter { it.type == "episode" }
            .map { it.toMediaItem() }
}

data class Page<T>(val items: List<T>, val start: Int, val totalSize: Int) {
    val hasMore: Boolean get() = start + items.size < totalSize
}

/**
 * The episode to highlight on a show page: Plex's on-deck episode if present,
 * otherwise the first episode that has not been watched to the end.
 */
fun nextEpisode(show: MediaItem, episodes: List<MediaItem>): MediaItem? {
    show.onDeck?.let { onDeck -> return episodes.firstOrNull { it.ratingKey == onDeck.ratingKey } ?: onDeck }
    return episodes.firstOrNull { it.type == MediaType.EPISODE && (it.viewCount == 0 || it.progress != null) }
}
