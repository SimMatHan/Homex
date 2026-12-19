package dk.simon.plexhome.data.pms

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ContinueWatchingActionsTest {

    private val server = MockWebServer()
    private lateinit var repo: LibraryRepository

    @Before
    fun setUp() {
        server.start()
        val config = ServerConfig("S", "id", server.url("/").toString(), "tok", ConnectionKind.REMOTE)
        repo = LibraryRepository(PmsApiProvider(OkHttpClient(), Fixtures.json).forServer(config))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `remove is a PUT to the action the Plex app uses`() = runTest {
        server.enqueue(MockResponse.Builder().build())
        repo.removeFromContinueWatching("42256")
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/actions/removeFromContinueWatching", request.url.encodedPath)
        assertEquals("42256", request.url.queryParameter("ratingKey"))
    }

    @Test
    fun `mark watched uses the verified scrobble call`() = runTest {
        server.enqueue(MockResponse.Builder().build())
        repo.markWatched("42256")
        val url = server.takeRequest().url
        assertEquals("/:/scrobble", url.encodedPath)
        assertEquals("42256", url.queryParameter("key"))
    }
}
