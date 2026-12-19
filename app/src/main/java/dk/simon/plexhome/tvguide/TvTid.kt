package dk.simon.plexhome.tvguide

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * TV 2's public TV guide (the data behind tvtid.tv2.dk). No login. All calls verified with curl,
 * see fixtures/tvtid_*.json. Times are Unix seconds.
 */
interface TvTidApi {
    @GET("schedules/channels")
    suspend fun channels(): TvTidChannels

    /** One day (Danish date, yyyy-MM-dd) for several channels: `?ch=1&ch=3&…`. */
    @GET("epg/dayviews/{date}")
    suspend fun dayview(@Path("date") date: String, @Query("ch") channels: List<String>): List<TvTidDay>

    @GET("schedules/channels/{channelId}/programs/{programId}")
    suspend fun program(@Path("channelId") channelId: String, @Path("programId") programId: String): TvTidProgramResponse

    companion object {
        const val BASE_URL = "https://tvtid-api.api.tv2.dk/api/tvtid/v1/"
    }
}

@Serializable
data class TvTidChannels(val channels: List<TvTidChannel> = emptyList())

@Serializable
data class TvTidChannel(
    val id: String,
    val title: String = "",
    val logo: String? = null,
    val icon: String? = null,
    val sort: Int = 0,
)

@Serializable
data class TvTidDay(val id: String, val programs: List<TvTidProgram> = emptyList())

@Serializable
data class TvTidProgram(
    val id: String,
    val title: String = "",
    val start: Long,
    val stop: Long,
    val categories: List<String> = emptyList(),
    val live: Boolean = false,
    val premiere: Boolean = false,
    val rerun: Boolean = false,
)

@Serializable
data class TvTidProgramResponse(val program: TvTidProgramDetail)

@Serializable
data class TvTidProgramDetail(
    val id: String,
    val title: String = "",
    val desc: String? = null,
    val orgTitle: String? = null,
    val prodYear: Int? = null,
    val categories: List<String> = emptyList(),
    val series: TvTidSeries? = null,
    val imgs: TvTidImages? = null,
)

@Serializable
data class TvTidSeries(val episode: Int? = null, val season: Int? = null)

@Serializable
data class TvTidImages(val images: List<TvTidImage> = emptyList())

@Serializable
data class TvTidImage(val url: String, @SerialName("scaleUrl") val scaleUrl: String? = null)
