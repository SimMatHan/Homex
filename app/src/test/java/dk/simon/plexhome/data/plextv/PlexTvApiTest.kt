package dk.simon.plexhome.data.plextv

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.PlexClientInfo
import dk.simon.plexhome.data.PlexHeadersInterceptor
import dk.simon.plexhome.data.PlexTokenProvider
import dk.simon.plexhome.data.session.ConnectionKind
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class PlexTvApiTest {

    private val server = MockWebServer()
    private lateinit var api: PlexTvApi

    @Before
    fun setUp() {
        server.start()
        val client = OkHttpClient.Builder()
            .addInterceptor(
                PlexHeadersInterceptor(
                    { PlexClientInfo("client-123", "Plex Home", "0.2.0", "Android", "Chromecast") },
                    PlexTokenProvider { null },
                ),
            )
            .build()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(Fixtures.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PlexTvApi::class.java)
    }

    @After
    fun tearDown() = server.close()

    private fun enqueueFixture(name: String) =
        server.enqueue(MockResponse.Builder().body(Fixtures.read(name)).build())

    @Test
    fun `createPin parses recorded pin and sends Plex headers`() = runTest {
        enqueueFixture("plextv_pin_created.json")

        val pin = api.createPin()

        assertEquals(1178488907L, pin.id)
        assertEquals("RWBX", pin.code)
        assertEquals(900, pin.expiresIn)
        assertNull(pin.authToken)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v2/pins", request.url.encodedPath)
        assertNull("PIN must not be strong", request.url.queryParameter("strong"))
        assertEquals("application/json", request.headers["Accept"])
        assertEquals("client-123", request.headers["X-Plex-Client-Identifier"])
        assertEquals("Plex Home", request.headers["X-Plex-Product"])
    }

    @Test
    fun `checkPin exposes auth token once linked`() = runTest {
        enqueueFixture("plextv_pin_linked.json")
        assertEquals("FAKE_AUTH_TOKEN", api.checkPin(1178488907L).authToken)
    }

    @Test
    fun `user validates with explicit token`() = runTest {
        enqueueFixture("plextv_user.json")

        val user = api.user("my-token")

        assertEquals(12345678L, user.id)
        assertEquals("my-token", server.takeRequest().headers["X-Plex-Token"])
    }

    @Test
    fun `resources map to a shared server with local, remote and relay connections`() = runTest {
        enqueueFixture("plextv_resources.json")

        val resources = api.resources("account-token")
        val request = server.takeRequest()
        assertEquals("1", request.url.queryParameter("includeHttps"))
        assertEquals("1", request.url.queryParameter("includeRelay"))

        val servers = resources.toServerCandidates("account-token")
        assertEquals(1, servers.size)
        val s = servers.single()
        assertEquals("Friends Server", s.name)
        assertEquals("0123456789abcdef0123456789abcdef01234567", s.machineIdentifier)
        assertEquals("shared servers use their own access token", "FAKE_SERVER_TOKEN", s.accessToken)
        assertFalse(s.owned)
        assertEquals(
            listOf(ConnectionKind.LOCAL, ConnectionKind.REMOTE, ConnectionKind.RELAY),
            s.connections.map { it.kind },
        )
    }
}
