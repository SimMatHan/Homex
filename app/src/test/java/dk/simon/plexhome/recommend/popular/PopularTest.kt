package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.pms.PmsApiProvider
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.playback.MetadataProviderApi
import dk.simon.plexhome.recommend.TasteProfile
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class PopularTest {

    // ---- Netflix Top 10 ----

    private fun netflix(country: String = "DK") =
        NetflixTop10Parser.parse(Buffer().writeUtf8(Fixtures.read("netflix_top10_sample.tsv")), country)

    @Test
    fun `netflix top 10 keeps only the newest danish week, films and tv`() {
        val titles = netflix()

        assertEquals(10, titles.count { it.type == PopularType.MOVIE })
        assertEquals("Bad Day", titles.first { it.type == PopularType.MOVIE }.title)
        assertEquals(1, titles.first { it.type == PopularType.MOVIE }.rank)
        assertTrue(titles.none { it.title == "Proxies" }) // Argentina
        assertEquals("Nr. 1 på Netflix", titles.first().reason)
    }

    @Test
    fun `a show listed with two seasons appears once with its best rank`() {
        val hunting = netflix().filter { it.title == "The Hunting Wives" }
        assertEquals(1, hunting.size)
        assertEquals(5, hunting.single().rank)
    }

    @Test
    fun `other countries work too`() {
        assertTrue(netflix("SE").isNotEmpty())
        assertTrue(netflix("XX").isEmpty())
    }

    // ---- Library matching ----

    private val server = MockWebServer()
    private val paths = mutableListOf<String>()
    private lateinit var matcher: LibraryMatcher
    private val cache = object : MatchCache {
        val map = HashMap<String, CachedMatch>()
        override fun get(key: String) = map[key]
        override fun put(key: String, match: CachedMatch) { map[key] = match }
    }
    private var now = 1_000_000L

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(paths) { paths += request.url.encodedPath }
                val body = when (request.url.encodedPath) {
                    "/library/metadata/matches" -> Fixtures.read("metadata_provider_matches_tmdb.json")
                    "/library/all" ->
                        if (request.url.queryParameter("guid") == "plex://movie/5d7768374de0ee001fccc04a") {
                            Fixtures.read("pms_library_all_by_guid.json")
                        } else {
                            """{"MediaContainer":{"size":0}}"""
                        }
                    "/hubs/search" -> Fixtures.read("pms_hubs_search_holiday.json")
                    // Full item after a guid match (same recorded item as the guid lookup).
                    "/library/metadata/5969" -> Fixtures.read("pms_library_all_by_guid.json")
                    else -> Fixtures.read("pms_metadata_movie.json")
                }
                return MockResponse.Builder().body(body).build()
            }
        }
        server.start()
        val provider = Retrofit.Builder().baseUrl(server.url("/"))
            .addConverterFactory(Fixtures.json.asConverterFactory("application/json".toMediaType()))
            .build().create(MetadataProviderApi::class.java)
        val config = ServerConfig("S", "id", server.url("/").toString(), "tok", ConnectionKind.REMOTE)
        val pms = PmsApiProvider(OkHttpClient(), Fixtures.json).forServer(config)
        matcher = LibraryMatcher(provider, { pms }, cache, clock = { now })
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `tmdb id goes through the plex guid to the full server item`() = runTest {
        val popular = PopularTitle("The 'Burbs", PopularType.MOVIE, PopularSource.NETFLIX, rank = 3, tmdbId = 11974)

        val matched = matcher.match(listOf(popular)).single()

        assertEquals("5969", matched.item.ratingKey)
        // The guid lookup has no Rating list, so the full item is read once (IMDb for shows).
        assertEquals(listOf("/library/metadata/matches", "/library/all", "/library/metadata/5969"), paths)
    }

    @Test
    fun `titles without ids are found by exact title search`() = runTest {
        val matched = matcher.match(listOf(PopularTitle("The Holiday", PopularType.MOVIE, PopularSource.NETFLIX_TOP10, 8)))
        assertEquals("114709", matched.single().item.ratingKey)
        assertEquals("/hubs/search", paths.single())
    }

    @Test
    fun `misses are cached for a week, hits for a month`() = runTest {
        val missing = PopularTitle("Not On Server", PopularType.MOVIE, PopularSource.NETFLIX_TOP10, 1)
        matcher.match(listOf(missing))
        matcher.match(listOf(missing))
        assertEquals("second lookup served from cache", 1, paths.size)

        now += LibraryMatcher.MISS_TTL_MS + 1
        matcher.match(listOf(missing))
        assertEquals(2, paths.size)
        assertNull(cache.map.values.single().ratingKey)
    }

    @Test
    fun `title normalisation ignores case, curly quotes and accents`() {
        assertEquals(LibraryMatcher.normalise("Gabby’s Dollhouse"), LibraryMatcher.normalise("gabby's dollhouse"))
        assertEquals("pokemon", LibraryMatcher.normalise("Pokémon"))
    }

    // ---- Ranking ----

    private fun matched(key: String, title: String, source: PopularSource, rank: Int, genres: List<String> = emptyList()) =
        MatchedTitle(
            PopularTitle(title, PopularType.MOVIE, source, rank),
            MediaItem(key, MediaType.MOVIE, title, genres = genres),
        )

    @Test
    fun `popular and to my taste beats only popular, and the reason says both`() {
        val watched = MediaItem("w", MediaType.MOVIE, "Slow Horses", genres = listOf("Drama", "Kriminalitet"), viewCount = 1, lastViewedAt = 1)
        val profile = TasteProfile.build(listOf(watched), nowSeconds = 1)
        val recs = PopularityRecommender.rank(
            listOf(
                matched("a", "Kids Show", PopularSource.NETFLIX_TOP10, 1, listOf("Animation")),
                matched("b", "Crime Drama", PopularSource.NETFLIX_TOP10, 3, listOf("Krimi", "Drama")),
            ),
            profile,
            limit = 10,
        )

        assertEquals("Crime Drama", recs.first().item.title)
        assertEquals("Nr. 3 på Netflix · minder om Slow Horses", recs.first().reason)
        assertEquals("Nr. 1 på Netflix", recs.last().reason)
    }

    @Test
    fun `popular on several services counts extra`() {
        val one = listOf(PopularTitle("X", PopularType.MOVIE, PopularSource.HBO, 5))
        val two = one + PopularTitle("X", PopularType.MOVIE, PopularSource.NETFLIX, 5)
        assertTrue(PopularityRecommender.popularity(two) > PopularityRecommender.popularity(one))
    }
}
