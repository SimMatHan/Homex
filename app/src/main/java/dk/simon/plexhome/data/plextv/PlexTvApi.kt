package dk.simon.plexhome.data.plextv

import dk.simon.plexhome.data.model.PinDto
import dk.simon.plexhome.data.model.PlexResourceDto
import dk.simon.plexhome.data.model.PlexUserDto
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** plex.tv account API. Common headers and the account token are added by [dk.simon.plexhome.data.PlexHeadersInterceptor]. */
interface PlexTvApi {

    /** Creates a short link code (no `strong=true`) for plex.tv/link. */
    @POST("api/v2/pins")
    suspend fun createPin(): PinDto

    @GET("api/v2/pins/{id}")
    suspend fun checkPin(@Path("id") id: Long): PinDto

    /** Validates a token. The token is passed explicitly because it is not stored yet. */
    @GET("api/v2/user")
    suspend fun user(@Header("X-Plex-Token") token: String): PlexUserDto

    @GET("api/v2/resources")
    suspend fun resources(
        @Header("X-Plex-Token") token: String,
        @Query("includeHttps") includeHttps: Int = 1,
        @Query("includeRelay") includeRelay: Int = 1,
    ): List<PlexResourceDto>

    companion object {
        const val BASE_URL = "https://plex.tv/"
    }
}
