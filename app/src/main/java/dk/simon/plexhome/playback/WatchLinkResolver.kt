package dk.simon.plexhome.playback

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.domain.MediaType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.ConcurrentHashMap

/**
 * Plex's metadata provider (plex.tv account token). Verified with curl, see
 * fixtures/metadata_provider_matches_*.json: returns `slug` and a ready `publicPagesURL`.
 */
interface MetadataProviderApi {
    /** type 1 = movie, 2 = show. */
    @GET("library/metadata/matches")
    suspend fun matches(@Query("guid") guid: String, @Query("type") type: Int): MatchesResponse

    companion object {
        const val BASE_URL = "https://metadata.provider.plex.tv/"
    }
}

@Serializable
data class MatchesResponse(@SerialName("MediaContainer") val mediaContainer: MatchesContainer)

@Serializable
data class MatchesContainer(@SerialName("Metadata") val metadata: List<MatchDto> = emptyList())

@Serializable
data class MatchDto(
    val type: String? = null,
    /** Plex's own id, e.g. plex://movie/5d7768374de0ee001fccc04a – the server can be searched by it. */
    val guid: String? = null,
    val year: Int? = null,
    val title: String? = null,
    val slug: String? = null,
    val publicPagesURL: String? = null,
)

/** Finds the https://watch.plex.tv page for a movie or show from its IMDb/TMDB guid. Cached. */
class WatchLinkResolver(private val api: MetadataProviderApi) {

    private val cache = ConcurrentHashMap<String, String>()

    suspend fun publicPageUrl(guids: List<String>, type: MediaType): String? {
        val typeCode = if (type == MediaType.MOVIE) 1 else 2
        val segment = if (type == MediaType.MOVIE) "movie" else "show"
        val candidates = guids.filter { it.startsWith("imdb://") } + guids.filter { it.startsWith("tmdb://") }
        for (guid in candidates) {
            cache["$typeCode|$guid"]?.let { return it }
            val match = runCatching { api.matches(guid, typeCode).mediaContainer.metadata.firstOrNull() }
                .onFailure { PlexLog.w("Slug lookup failed for $guid", it) }
                .getOrNull() ?: continue
            val url = match.publicPagesURL ?: match.slug?.let { "https://watch.plex.tv/$segment/$it" } ?: continue
            cache["$typeCode|$guid"] = url
            return url
        }
        return null
    }
}
