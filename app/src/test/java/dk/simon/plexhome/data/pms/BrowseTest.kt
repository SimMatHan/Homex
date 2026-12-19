package dk.simon.plexhome.data.pms

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerResponse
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BrowseTest {

    private val server = MockWebServer()
    private lateinit var repo: BrowseRepository

    @Before
    fun setUp() {
        server.start()
        val config = ServerConfig("S", "id", server.url("/").toString(), "tok", ConnectionKind.REMOTE)
        repo = BrowseRepository(PmsApiProvider(OkHttpClient(), Fixtures.json).forServer(config))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `filters map to the curl-verified Plex parameters`() {
        val query = BrowseQuery(
            type = LibraryType.MOVIE,
            genre = GenreOption("Action", setOf("787", "606")),
            decade = 1990,
            sort = SortOption.RATING,
            unwatchedOnly = true,
            title = "  matrix ",
        )
        assertEquals(
            mapOf("sort" to "audienceRating:desc", "genre" to "606,787", "decade" to "1990", "unwatched" to "1", "title" to "matrix"),
            query.filters(),
        )
        assertTrue(query.isFiltered)
        assertEquals(mapOf("sort" to "addedAt:desc"), BrowseQuery(LibraryType.SHOW).filters())
        assertTrue(!BrowseQuery(LibraryType.SHOW, sort = SortOption.TITLE).isFiltered)
    }

    @Test
    fun `Danish and English genre tags are merged into one OR-combined option`() {
        val raw = Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read("pms_section_genres_movies.json"))
            .mediaContainer.directories.map { it.title to it.key }

        val genres = BrowseRepository.mergeGenres(raw)

        val adventure = genres.single { it.label == "Eventyr" }
        assertEquals(setOf("787", "1036192"), adventure.keys) // "Adventure" + "Eventyr"
        val kids = genres.single { it.label == "Børn" }
        assertEquals(setOf("1037055", "3991"), kids.keys) // "Børn" + "Children"
        assertTrue(genres.any { it.label == "Historie" }) // trailing space in the server's tag
        assertEquals(genres.map { it.label.lowercase() }.sorted(), genres.map { it.label.lowercase() })
        assertEquals(genres.size, genres.map { it.label }.distinct().size)
    }

    @Test
    fun `a library page uses the section endpoint with paging headers`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_library_all_shows_filtered.json")).build())

        val page = repo.page(BrowseQuery(LibraryType.SHOW, libraryId = "4", unwatchedOnly = true), start = 60, size = 60)

        val request = server.takeRequest()
        assertEquals("/library/sections/4/all", request.url.encodedPath)
        assertEquals("1", request.url.queryParameter("unwatched"))
        assertEquals("60", request.headers["X-Plex-Container-Start"])
        assertEquals("60", request.headers["X-Plex-Container-Size"])
        assertEquals(6017, page.totalSize)
        assertTrue(page.hasMore)
    }

    @Test
    fun `all libraries browse library_all with the media type`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_library_all_shows_filtered.json")).build())

        repo.page(BrowseQuery(LibraryType.SHOW, libraryId = null, decade = 2010), start = 0, size = 60)

        val url = server.takeRequest().url
        assertEquals("/library/all", url.encodedPath)
        assertEquals("2", url.queryParameter("type"))
        assertEquals("2010", url.queryParameter("decade"))
        assertNull(url.queryParameter("genre"))
    }

    @Test
    fun `genres of several libraries are fetched and merged`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_section_genres_shows.json")).build())
        server.enqueue(MockResponse.Builder().code(500).build())

        val genres = repo.genres(listOf(Library("4", "Serier", LibraryType.SHOW), Library("9", "Børneserier", LibraryType.SHOW)))

        assertTrue(genres.isNotEmpty())
        assertEquals("/library/sections/4/genre", server.takeRequest().url.encodedPath)
        assertEquals("/library/sections/9/genre", server.takeRequest().url.encodedPath)
    }
}
