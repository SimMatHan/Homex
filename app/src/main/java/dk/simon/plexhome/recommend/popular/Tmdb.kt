package dk.simon.plexhome.recommend.popular

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import java.time.LocalDate

/**
 * The Movie Database (free API key in local.properties → BuildConfig.TMDB_API_KEY).
 * Streaming availability per country comes from JustWatch via TMDB. All calls verified with curl,
 * see fixtures/tmdb_*.json.
 */
interface TmdbApi {
    /** [type] is "movie" or "tv". */
    @GET("discover/{type}")
    suspend fun discover(@Path("type") type: String, @QueryMap filters: Map<String, String>): TmdbPage

    @GET("search/multi")
    suspend fun searchMulti(@Query("query") query: String, @Query("language") language: String = "da-DK"): TmdbPage

    companion object {
        const val BASE_URL = "https://api.themoviedb.org/3/"
    }
}

@Serializable
data class TmdbPage(val results: List<TmdbResult> = emptyList())

@Serializable
data class TmdbResult(
    val id: Long,
    val title: String? = null,
    val name: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val popularity: Double? = null,
) {
    val displayTitle: String get() = title ?: name.orEmpty()
    val year: Int? get() = (releaseDate ?: firstAirDate)?.take(4)?.toIntOrNull()
}

/** TMDB watch provider ids for Denmark (from /watch/providers/{movie,tv}?watch_region=DK). */
enum class DanishService(val source: PopularSource, val tmdbProviderId: Int) {
    NETFLIX(PopularSource.NETFLIX, 8),
    PRIME(PopularSource.PRIME, 119),
    HBO(PopularSource.HBO, 1899),
    VIAPLAY(PopularSource.VIAPLAY, 76),
    TV2(PopularSource.TV2_PLAY, 383),
    DR(PopularSource.DR_TV, 620),
}

/**
 * "Popular on [service] in Denmark right now". Plain popularity returns evergreen catalogue titles
 * (House, Law & Order), so the lists are limited to recent releases: movies from the last
 * 18 months, shows that premiered in the last 2 years, without kids/news/soap.
 */
class TmdbServiceList(
    private val api: TmdbApi,
    private val service: DanishService,
    private val type: PopularType,
    private val today: () -> LocalDate = LocalDate::now,
    private val size: Int = 15,
    /** NOW = popular recent releases; ALL_TIME = best rated in the service's Danish catalogue. */
    private val kind: PopularKind = PopularKind.NOW,
) : PopularList {

    override suspend fun fetch(): List<PopularTitle> =
        api.discover(if (type == PopularType.MOVIE) "movie" else "tv", filters())
            .results.take(size)
            .mapIndexed { index, result ->
                PopularTitle(result.displayTitle, type, service.source, index + 1, result.id, result.year, kind)
            }

    internal fun filters(): Map<String, String> = buildMap {
        put("watch_region", "DK")
        put("with_watch_providers", service.tmdbProviderId.toString())
        put("with_watch_monetization_types", "flatrate")
        put("sort_by", "popularity.desc")
        put("language", "da-DK")
        if (kind == PopularKind.ALL_TIME) {
            // Verified with curl: HBO Max DK → The Dark Knight, Chernobyl, The Wire, …
            put("sort_by", "vote_average.desc")
            put("vote_count.gte", if (type == PopularType.MOVIE) "1000" else "300")
            if (type == PopularType.SHOW) put("without_genres", "10762,10763,10766")
            return@buildMap
        }
        if (type == PopularType.MOVIE) {
            put("primary_release_date.gte", today().minusMonths(18).toString())
            put("vote_count.gte", "30")
        } else {
            put("first_air_date.gte", today().minusYears(2).toString())
            put("vote_count.gte", "10")
            put("without_genres", "10762,10763,10766") // Kids, News, Soap
        }
    }
}

/** Gives Netflix Top 10 entries (titles only) a TMDB id, so they can be matched precisely. */
class TmdbIdentified(private val api: TmdbApi, private val delegate: PopularList) : PopularList {
    override suspend fun fetch(): List<PopularTitle> = delegate.fetch().map { title ->
        if (title.tmdbId != null) return@map title
        val wanted = if (title.type == PopularType.MOVIE) "movie" else "tv"
        val hit = runCatching { api.searchMulti(title.title).results }.getOrDefault(emptyList())
            .firstOrNull { it.mediaType == wanted && LibraryMatcher.normalise(it.displayTitle) == LibraryMatcher.normalise(title.title) }
        if (hit != null) title.copy(tmdbId = hit.id, year = hit.year) else title
    }
}
