package dk.simon.plexhome.recommend

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.PmsApiProvider
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.LibraryType
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FilteredQueryTest {

    private val server = MockWebServer()
    private lateinit var source: PlexRecommendationSource

    @Before
    fun setUp() {
        server.start()
        val config = ServerConfig("S", "id", server.url("/").toString(), "tok", ConnectionKind.REMOTE)
        val repo = LibraryRepository(PmsApiProvider(OkHttpClient(), Fixtures.json).forServer(config))
        source = PlexRecommendationSource { repo }
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `watched movies use the verified viewCount filter, newest first`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_watched_movies.json")).build())

        val watched = source.watched(Library("3", "Film", LibraryType.MOVIE))

        assertEquals(6, watched.size)
        val url = server.takeRequest().url
        assertEquals("/library/sections/3/all", url.encodedPath)
        assertTrue(url.encodedQuery!!, "viewCount%3E%3E=1" in url.encodedQuery!!)
        assertEquals("lastViewedAt:desc", url.queryParameter("sort"))
    }

    @Test
    fun `watched shows use viewedLeafCount`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_watched_shows.json")).build())
        source.watched(Library("4", "Serier", LibraryType.SHOW))
        assertTrue("viewedLeafCount%3E%3E=1" in server.takeRequest().url.encodedQuery!!)
    }

    @Test
    fun `candidates are unwatched, best rated and newest`() = runTest {
        repeat(2) { server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_unwatched_movies.json")).build()) }

        val candidates = source.candidates(Library("3", "Film", LibraryType.MOVIE))

        assertEquals(50, candidates.size)
        val sorts = (1..2).map { server.takeRequest().url }.onEach { assertEquals("1", it.queryParameter("unwatched")) }
            .map { it.queryParameter("sort") }.toSet()
        assertEquals(setOf("audienceRating:desc", "addedAt:desc"), sorts)
    }
}
