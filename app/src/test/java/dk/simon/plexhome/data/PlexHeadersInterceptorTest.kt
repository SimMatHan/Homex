package dk.simon.plexhome.data

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class PlexHeadersInterceptorTest {

    private val server = MockWebServer()
    private var token: String? = "provided-token"
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server.start()
        client = OkHttpClient.Builder()
            .addInterceptor(
                PlexHeadersInterceptor(
                    { PlexClientInfo("cid", "Plex Home", "1.2.3", "Android", "Chromecast") },
                    PlexTokenProvider { token },
                ),
            )
            .build()
    }

    @After
    fun tearDown() = server.close()

    private fun call(request: Request.Builder = Request.Builder().url(server.url("/x"))) =
        server.enqueue(MockResponse.Builder().body("{}").build()).also {
            client.newCall(request.build()).execute().close()
        }.let { server.takeRequest() }

    @Test
    fun `adds all common Plex headers`() {
        val headers = call().headers
        assertEquals("application/json", headers["Accept"])
        assertEquals("Plex Home", headers["X-Plex-Product"])
        assertEquals("1.2.3", headers["X-Plex-Version"])
        assertEquals("cid", headers["X-Plex-Client-Identifier"])
        assertEquals("Android", headers["X-Plex-Platform"])
        assertEquals("Chromecast", headers["X-Plex-Device"])
        assertEquals("provided-token", headers["X-Plex-Token"])
    }

    @Test
    fun `omits token when provider has none`() {
        token = null
        assertNull(call().headers["X-Plex-Token"])
    }

    @Test
    fun `explicit token header wins`() {
        val request = Request.Builder().url(server.url("/x")).header("X-Plex-Token", "explicit")
        assertEquals("explicit", call(request).headers["X-Plex-Token"])
    }

    @Test
    fun `token in query string is not duplicated as header`() {
        val request = Request.Builder().url(server.url("/x?X-Plex-Token=inurl"))
        assertNull(call(request).headers["X-Plex-Token"])
    }
}
