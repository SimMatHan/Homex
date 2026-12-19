package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.Fixtures
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.LocalDate

class TmdbTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val server = MockWebServer()
    private lateinit var api: TmdbApi
    private val today = LocalDate.of(2026, 12, 19)

    @Before
    fun setUp() {
        server.start()
        api = Retrofit.Builder().baseUrl(server.url("/3/"))
            .addConverterFactory(Fixtures.json.asConverterFactory("application/json".toMediaType()))
            .build().create(TmdbApi::class.java)
    }

    @After
    fun tearDown() = server.close()

    private fun enqueue(fixture: String) = server.enqueue(MockResponse.Builder().body(Fixtures.read(fixture)).build())

    @Test
    fun `hbo shows use the verified filters for recent danish availability`() = runTest {
        enqueue("tmdb_discover_tv_hbo.json")

        val titles = TmdbServiceList(api, DanishService.HBO, PopularType.SHOW, today = { today }).fetch()

        val url = server.takeRequest().url
        assertEquals("/3/discover/tv", url.encodedPath)
        assertEquals("DK", url.queryParameter("watch_region"))
        assertEquals("1899", url.queryParameter("with_watch_providers"))
        assertEquals("flatrate", url.queryParameter("with_watch_monetization_types"))
        assertEquals("2024-12-19", url.queryParameter("first_air_date.gte"))
        assertEquals("10762,10763,10766", url.queryParameter("without_genres"))
        assertEquals("The Pitt", titles.first().title)
        assertEquals(1, titles.first().rank)
        assertEquals(PopularSource.HBO, titles.first().source)
        assertEquals("Populær på HBO Max", titles.first().reason)
        assertEquals(6, titles.size)
    }

    @Test
    fun `netflix movies are limited to the last 18 months`() = runTest {
        enqueue("tmdb_discover_movie_netflix.json")

        val titles = TmdbServiceList(api, DanishService.NETFLIX, PopularType.MOVIE, today = { today }).fetch()

        val url = server.takeRequest().url
        assertEquals("/3/discover/movie", url.encodedPath)
        assertEquals("2025-06-19", url.queryParameter("primary_release_date.gte"))
        assertNull(url.queryParameter("without_genres"))
        assertEquals(PopularType.MOVIE, titles.first().type)
        assertEquals(2026, titles.first { it.title == "Bad Day" }.year)
    }

    @Test
    fun `netflix top 10 titles get a tmdb id from search`() = runTest {
        enqueue("tmdb_search_multi.json")
        val top10 = PopularList { listOf(PopularTitle("The Hunting Wives", PopularType.SHOW, PopularSource.NETFLIX_TOP10, 5)) }

        val enriched = TmdbIdentified(api, top10).fetch().single()

        assertEquals(244447L, enriched.tmdbId)
        assertEquals(2025, enriched.year)
        assertEquals("The Hunting Wives", server.takeRequest().url.queryParameter("query"))
    }

    @Test
    fun `cached list is reused, refreshed when old and kept when refreshing fails`() = runTest {
        var now = 0L
        var calls = 0
        var failing = false
        val delegate = PopularList {
            calls++
            if (failing) error("offline")
            listOf(PopularTitle("X$calls", PopularType.MOVIE, PopularSource.NETFLIX, 1))
        }
        val cached = CachedPopularList(tmp.newFile("list.json"), Fixtures.json, maxAgeMillis = 1000, clock = { now }, delegate = delegate)

        assertEquals("X1", cached.fetch().single().title)
        now = 500
        assertEquals("X1", cached.fetch().single().title)
        now = 2000
        assertEquals("X2", cached.fetch().single().title)
        now = 4000
        failing = true
        assertEquals("stale copy when offline", "X2", cached.fetch().single().title)
        assertEquals(3, calls)
    }
}
