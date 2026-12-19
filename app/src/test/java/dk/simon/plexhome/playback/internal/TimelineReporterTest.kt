package dk.simon.plexhome.playback.internal

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.pms.PmsApi
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.data.pms.PmsApiProvider
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TimelineReporterTest {

    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()
    private var failing = false
    private lateinit var api: PmsApi
    private var now = 0L

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(requests) { requests += request }
                if (failing) return MockResponse.Builder().code(500).build()
                return if (request.url.encodedPath == "/:/timeline") {
                    MockResponse.Builder().body(Fixtures.read("pms_timeline_response.json")).build()
                } else {
                    MockResponse.Builder().build()
                }
            }
        }
        server.start()
        val config = ServerConfig("S", "id", server.url("/").toString(), "tok", ConnectionKind.REMOTE)
        api = PmsApiProvider(OkHttpClient(), Fixtures.json).forServer(config)
    }

    @After
    fun tearDown() = server.close()

    private fun reporter() = TimelineReporter(api, "42255", durationMillis = 1_000_000, clock = { now })
    private fun timelines() = requests.filter { it.url.encodedPath == "/:/timeline" }
    private fun scrobbles() = requests.filter { it.url.encodedPath == "/:/scrobble" }

    @Test
    fun `timeline uses the verified query and is sent every 10 seconds while playing`() = runTest {
        val r = reporter()
        r.onProgress(5_000, playing = true) // first tick sends
        now = 5_000; r.onProgress(10_000, playing = true) // too soon
        now = 10_000; r.onProgress(15_000, playing = true) // due

        assertEquals(2, timelines().size)
        val url = timelines().first().url
        assertEquals("42255", url.queryParameter("ratingKey"))
        assertEquals("/library/metadata/42255", url.queryParameter("key"))
        assertEquals("playing", url.queryParameter("state"))
        assertEquals("5000", url.queryParameter("time"))
        assertEquals("1000000", url.queryParameter("duration"))
        assertEquals("com.plexapp.plugins.library", url.queryParameter("identifier"))
    }

    @Test
    fun `pause is reported immediately`() = runTest {
        val r = reporter()
        r.onProgress(5_000, playing = true)
        now = 1_000; r.onProgress(6_000, playing = false)

        assertEquals(listOf("playing", "paused"), timelines().map { it.url.queryParameter("state") })
    }

    @Test
    fun `scrobbles exactly once past 90 percent`() = runTest {
        val r = reporter()
        r.onProgress(899_000, playing = true)
        assertFalse(r.scrobbled)
        now = 20_000; r.onProgress(901_000, playing = true)
        now = 40_000; r.onProgress(950_000, playing = true)
        r.onStopped(990_000)

        assertTrue(r.scrobbled)
        assertEquals(1, scrobbles().size)
        assertEquals("42255", scrobbles().single().url.queryParameter("key"))
        assertEquals("stopped", timelines().last().url.queryParameter("state"))
    }

    @Test
    fun `server errors never throw into the player`() = runTest {
        failing = true
        val r = reporter()
        r.onProgress(5_000, playing = true)
        r.onStopped(950_000)
        assertEquals(3, requests.size) // timeline, stopped timeline, scrobble – all attempted
    }
}
