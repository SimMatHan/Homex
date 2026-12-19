package dk.simon.plexhome.data.pms

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LibraryRepositoryTest {

    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()
    private var routes: Map<String, MockResponse> = emptyMap()
    private lateinit var repository: LibraryRepository

    private fun ok(fixture: String) = MockResponse.Builder().body(Fixtures.read(fixture)).build()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(requests) { requests += request }
                return routes[request.url.encodedPath] ?: MockResponse.Builder().code(404).build()
            }
        }
        server.start()
        val config = ServerConfig("S", "id", server.url("/").toString(), "token", ConnectionKind.REMOTE)
        repository = LibraryRepository(PmsApiProvider(OkHttpClient(), Fixtures.json).forServer(config))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `continue watching uses the hub`() = runTest {
        routes = mapOf("/hubs/continueWatching" to ok("pms_hubs_continue_watching.json"))

        val items = repository.continueWatching(limit = 12)

        assertEquals(3, items.size)
        assertEquals("12", requests.single().headers["X-Plex-Container-Size"])
    }

    @Test
    fun `continue watching falls back to onDeck when the hub is missing`() = runTest {
        // Same Metadata shape as the hub items; reuse the recently-added list as an onDeck stand-in.
        routes = mapOf("/library/onDeck" to ok("pms_library_recently_added.json"))

        val items = repository.continueWatching()

        assertEquals(5, items.size)
        assertEquals(listOf("/hubs/continueWatching", "/library/onDeck"), requests.map { it.url.encodedPath })
    }

    @Test
    fun `library items are paged with container headers and newest first`() = runTest {
        routes = mapOf("/library/sections/3/all" to ok("pms_section_all_movies.json"))

        val page = repository.libraryItems("3", start = 0, size = 30)

        assertEquals(4, page.items.size)
        assertEquals(15524, page.totalSize)
        assertTrue(page.hasMore)
        val request = requests.single()
        assertEquals("addedAt:desc", request.url.queryParameter("sort"))
        assertEquals("0", request.headers["X-Plex-Container-Start"])
        assertEquals("30", request.headers["X-Plex-Container-Size"])
    }

    @Test
    fun `item asks for on-deck so shows know their next episode`() = runTest {
        routes = mapOf("/library/metadata/42229" to ok("pms_metadata_show_ondeck.json"))

        val show = repository.item("42229")!!

        assertEquals("1", requests.single().url.queryParameter("includeOnDeck"))
        assertEquals(MediaType.SHOW, show.type)
        assertEquals("42255", show.onDeck?.ratingKey)
    }

    @Test
    fun `seasons and episodes come from children`() = runTest {
        routes = mapOf(
            "/library/metadata/42229/children" to ok("pms_metadata_show_seasons.json"),
            "/library/metadata/42230/children" to ok("pms_metadata_season_episodes.json"),
        )

        assertEquals(6, repository.seasons("42229").size)
        assertEquals(4, repository.episodes("42230").size)
    }

    @Test
    fun `libraries keep movie and show sections`() = runTest {
        routes = mapOf("/library/sections" to ok("pms_library_sections.json"))
        val libraries = repository.libraries()
        assertEquals(8, libraries.size)
        assertEquals("Biograf Film - Optaget i biografen og kan mangle undertekster", libraries.first().title)
    }

    @Test
    fun `next episode prefers plex on-deck, then first unwatched`() {
        val show = dk.simon.plexhome.domain.MediaItem("1", MediaType.SHOW, "Show")
        val e1 = dk.simon.plexhome.domain.MediaItem("e1", MediaType.EPISODE, "Show", viewCount = 1)
        val e2 = dk.simon.plexhome.domain.MediaItem("e2", MediaType.EPISODE, "Show", viewCount = 0)
        val e3 = dk.simon.plexhome.domain.MediaItem("e3", MediaType.EPISODE, "Show", viewCount = 0)

        assertEquals("e2", nextEpisode(show, listOf(e1, e2, e3))?.ratingKey)
        assertEquals("e3", nextEpisode(show.copy(onDeck = e3), listOf(e1, e2, e3))?.ratingKey)
        assertNull(nextEpisode(show, listOf(e1)))
    }
}
