package dk.simon.plexhome.data.pms

import dk.simon.plexhome.data.model.MediaContainerResponse
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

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

    /**
     * Section items with Plex filters, e.g. `viewCount>>=1` (key "viewCount>>", value "1"),
     * `unwatched=1`, `sort=lastViewedAt:desc`. Verified with curl.
     */
    @GET("library/sections/{sectionId}/all")
    suspend fun filteredSectionItems(
        @Path("sectionId") sectionId: String,
        @QueryMap filters: Map<String, String>,
        @Header(CONTAINER_START) start: Int = 0,
        @Header(CONTAINER_SIZE) size: Int = 50,
    ): MediaContainerResponse

    /**
     * Finds an item in any library by Plex guid (plex://movie/…, plex://show/…). Verified with curl;
     * tmdb:// and imdb:// guids are NOT supported by this filter (they return nothing).
     */
    @GET("library/all")
    suspend fun itemsByGuid(@Query("guid") guid: String): MediaContainerResponse

    /** All libraries of one type (1 = movie, 2 = show) with Plex filters; ~5 s unfiltered on a 19k library. */
    @GET("library/all")
    suspend fun allItems(
        @Query("type") type: Int,
        @QueryMap filters: Map<String, String>,
        @Header(CONTAINER_START) start: Int = 0,
        @Header(CONTAINER_SIZE) size: Int = 60,
    ): MediaContainerResponse

    /** Genres used in a library; keys are global tag ids and can be OR-combined: genre=606,1036913. */
    /** Similar titles and "more with …" hubs (verified with curl, fixtures/pms_related_*.json). */
    @GET("library/metadata/{ratingKey}/related")
    suspend fun related(@Path("ratingKey") ratingKey: String, @Query("count") count: Int = 24): MediaContainerResponse

    @GET("library/sections/{sectionId}/genre")
    suspend fun sectionGenres(@Path("sectionId") sectionId: String): MediaContainerResponse

    /** Server-wide search; results grouped in hubs by type (movie, show, episode, …). */
    @GET("hubs/search")
    suspend fun search(@Query("query") query: String, @Query("limit") limit: Int = 5): MediaContainerResponse

    /** For shows, `includeOnDeck=1` adds the next episode to watch under `OnDeck`. */
    @GET("library/metadata/{ratingKey}")
    suspend fun metadata(
        @Path("ratingKey") ratingKey: String,
        @Query("includeOnDeck") includeOnDeck: Int? = null,
    ): MediaContainerResponse

    /** Single item with streams (always present here) and intro/credits markers. */
    @GET("library/metadata/{ratingKey}")
    suspend fun playbackMetadata(
        @Path("ratingKey") ratingKey: String,
        @Query("includeMarkers") includeMarkers: Int = 1,
    ): MediaContainerResponse

    /** Reports playback position so "continue watching" stays in sync everywhere. */
    @GET(":/timeline")
    suspend fun timeline(
        @Query("ratingKey") ratingKey: String,
        @Query("key") key: String,
        @Query("state") state: String,
        @Query("time") timeMillis: Long,
        @Query("duration") durationMillis: Long,
        @Query("identifier") identifier: String = LIBRARY_IDENTIFIER,
    ): ResponseBody

    /** Marks as watched. */
    @GET(":/scrobble")
    suspend fun scrobble(
        @Query("key") ratingKey: String,
        @Query("identifier") identifier: String = LIBRARY_IDENTIFIER,
    ): ResponseBody

    /**
     * Hides an item from "Fortsæt med at se" (Plex keeps the watch state). The path is the one the
     * Plex app itself uses (found in its bundle); PUT as in Plex Web. Confirmed on the TV: removed
     * titles disappear from hubs/continueWatching.
     */
    @PUT("actions/removeFromContinueWatching")
    suspend fun removeFromContinueWatching(@Query("ratingKey") ratingKey: String): ResponseBody

    @GET("video/:/transcode/universal/stop")
    suspend fun stopTranscode(@Query("session") session: String): ResponseBody

    /** Show → seasons, season → episodes. */
    @GET("library/metadata/{ratingKey}/children")
    suspend fun children(@Path("ratingKey") ratingKey: String): MediaContainerResponse

    companion object {
        const val CONTAINER_START = "X-Plex-Container-Start"
        const val CONTAINER_SIZE = "X-Plex-Container-Size"
        const val LIBRARY_IDENTIFIER = "com.plexapp.plugins.library"
    }
}
