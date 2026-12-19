package dk.simon.plexhome.data.pms

import dk.simon.plexhome.data.model.MediaContainerResponse
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Plex Media Server endpoints, all verified with curl against the real server
 * (see fixtures/pms_*.json). The base URL is the selected server connection.
 */
interface PmsApi {

    @GET("library/sections")
    suspend fun sections(): MediaContainerResponse

    /** Continue watching: in-progress items plus the next episode of shows being watched. */
    @GET("hubs/continueWatching")
    suspend fun continueWatching(
        @Header(CONTAINER_SIZE) size: Int = 30,
    ): MediaContainerResponse

    /** Older fallback for [continueWatching]. */
    @GET("library/onDeck")
    suspend fun onDeck(
        @Header(CONTAINER_SIZE) size: Int = 30,
    ): MediaContainerResponse

    /** Mix of movies and seasons. */
    @GET("library/recentlyAdded")
    suspend fun recentlyAdded(
        @Header(CONTAINER_START) start: Int = 0,
        @Header(CONTAINER_SIZE) size: Int = 30,
    ): MediaContainerResponse

    @GET("library/sections/{sectionId}/all")
    suspend fun sectionItems(
        @Path("sectionId") sectionId: String,
        @Query("sort") sort: String = "addedAt:desc",
        @Header(CONTAINER_START) start: Int = 0,
        @Header(CONTAINER_SIZE) size: Int = 30,
    ): MediaContainerResponse

    /** For shows, `includeOnDeck=1` adds the next episode to watch under `OnDeck`. */
    @GET("library/metadata/{ratingKey}")
    suspend fun metadata(
        @Path("ratingKey") ratingKey: String,
        @Query("includeOnDeck") includeOnDeck: Int? = null,
    ): MediaContainerResponse

    /** Show → seasons, season → episodes. */
    @GET("library/metadata/{ratingKey}/children")
    suspend fun children(@Path("ratingKey") ratingKey: String): MediaContainerResponse

    companion object {
        const val CONTAINER_START = "X-Plex-Container-Start"
        const val CONTAINER_SIZE = "X-Plex-Container-Size"
    }
}
