package dk.simon.plexhome.data.pms

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.plextv.CandidateConnection
import dk.simon.plexhome.data.session.ConnectionKind
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class PmsProbeTest {

    private val server = MockWebServer()
    private val probe = PmsProbe(OkHttpClient(), Fixtures.json, timeoutMillis = 1_000)

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private val baseUri get() = server.url("/").toString().trimEnd('/')

    @Test
    fun `probe reads machine identifier from identity`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_identity.json")).build())

        val result = probe.probe(CandidateConnection(baseUri, ConnectionKind.REMOTE), "server-token")

        assertEquals("0123456789abcdef0123456789abcdef01234567", result.machineIdentifier)
        val request = server.takeRequest()
        assertEquals("/identity", request.url.encodedPath)
        assertEquals("server-token", request.headers["X-Plex-Token"])
    }

    @Test
    fun `probe reports failure instead of throwing`() = runTest {
        server.enqueue(MockResponse.Builder().code(401).build())

        val result = probe.probe(CandidateConnection(baseUri, ConnectionKind.REMOTE), "bad")

        assertNull(result.machineIdentifier)
        assertNotNull(result.error)
    }

    @Test
    fun `serverInfo reads friendly name from root`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_root.json")).build())

        val info = probe.serverInfo("$baseUri/", "server-token").mediaContainer

        assertEquals("Friends Server", info.friendlyName)
        assertEquals("1.43.3.10896-cb3ebc72d", info.version)
        assertEquals("/", server.takeRequest().url.encodedPath)
    }
}
