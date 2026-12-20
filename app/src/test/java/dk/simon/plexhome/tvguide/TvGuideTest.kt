package dk.simon.plexhome.tvguide

import dk.simon.plexhome.Fixtures
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Instant

class TvGuideTest {

    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()
    private lateinit var api: TvTidApi

    /** First programme in the recorded DR1 day: 1797656400. */
    private var now = Instant.ofEpochSecond(1797663900) // during TV AVISEN 21:00 (fixture)

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.url.encodedPath
                val body = when {
                    path.endsWith("/schedules/channels") -> Fixtures.read("tvtid_channels.json")
                    path.contains("/epg/dayviews/") -> Fixtures.read("tvtid_dayview.json")
                    path.contains("/programs/") -> Fixtures.read("tvtid_program.json")
                    else -> return MockResponse.Builder().code(404).build()
                }
                return MockResponse.Builder().body(body).build()
            }
        }
        server.start()
        api = Retrofit.Builder().baseUrl(server.url("/api/tvtid/v1/"))
            .addConverterFactory(Fixtures.json.asConverterFactory("application/json".toMediaType()))
            .build().create(TvTidApi::class.java)
    }

    @After
    fun tearDown() = server.close()

    private fun repo() = TvGuideRepository(api, clock = { now })

    @Test
    fun `channels follow the household's own list and carry their live app`() = runTest {
        val channels = repo().channels()
        // TV3 Max (12948) and See (695) are not in the 25-channel fixture, so they are skipped.
        assertEquals(listOf("DR1", "DR2", "DR Ramasjang", "TV3+", "TV3 Sport"), channels.map { it.name })
        assertEquals("DRTV", channels.first().live?.appName)
        assertEquals("https://www.dr.dk/drtv/kanal/dr1_20875", channels.first().live?.uri)
        assertTrue(channels.first().logoUrl!!.endsWith("/logo/1.png"))
        assertEquals("Norlys Play", channels.single { it.id == "6" }.live?.appName)
        assertEquals("norlysplay://tvguide", channels.single { it.id == "156" }.live?.uri)
    }

    @Test
    fun `one dayview request fetches every channel and programmes are sorted`() = runTest {
        val repo = repo()
        val day = repo.day(java.time.LocalDate.of(2026, 12, 19))
        val dayRequest = requests.single { it.url.encodedPath.contains("/epg/dayviews/2026-12-19") }
        assertEquals(repo.channels().map { it.id }, dayRequest.url.queryParameterValues("ch"))
        val dr1 = day.getValue("1")
        assertEquals(dr1.sortedBy { it.start }, dr1)
        assertFalse(dr1.first().categories.contains("Programmer"))
    }

    @Test
    fun `days are cached for half an hour`() = runTest {
        val repo = repo()
        val date = java.time.LocalDate.of(2026, 12, 19)
        repo.day(date)
        repo.day(date)
        assertEquals(1, requests.count { it.url.encodedPath.contains("/epg/dayviews/") })
        now = now.plusSeconds(31 * 60)
        repo.day(date)
        assertEquals(2, requests.count { it.url.encodedPath.contains("/epg/dayviews/") })
    }

    @Test
    fun `upcoming drops what has ended and merges day borders without duplicates`() {
        val a = TvProgram("a", "1", "A", Instant.ofEpochSecond(0), Instant.ofEpochSecond(100))
        val b = TvProgram("b", "1", "B", Instant.ofEpochSecond(100), Instant.ofEpochSecond(200))
        val c = TvProgram("c", "1", "C", Instant.ofEpochSecond(200), Instant.ofEpochSecond(300))
        val merged = TvGuideRepository.upcomingFrom(listOf(mapOf("1" to listOf(a, b)), mapOf("1" to listOf(b, c))), Instant.ofEpochSecond(150))
        assertEquals(listOf("b", "c"), merged.getValue("1").map { it.id })
        assertTrue(merged.getValue("1").first().isOnAt(Instant.ofEpochSecond(150)))
        assertEquals(0.5f, b.progressAt(Instant.ofEpochSecond(150)))
    }

    @Test
    fun `programme details give description, picture and episode`() = runTest {
        val program = TvProgram("52NvhjTCt", "1", "TV AVISEN", Instant.EPOCH, Instant.EPOCH)
        val details = repo().details(program)!!
        assertTrue(details.description!!.startsWith("TV Avisen"))
        assertTrue(details.imageUrl!!.startsWith("https://"))
        assertEquals("Afsnit 1502", details.episode)
        assertNull(details.year)
        assertEquals("/api/tvtid/v1/schedules/channels/1/programs/52NvhjTCt", requests.last().url.encodedPath)
    }

    @Test
    fun `every channel has an app, DR channels link straight to the channel`() {
        assertEquals(LiveTargets.channels.size, LiveTargets.channels.map { it.first }.distinct().size)
        LiveTargets.channels.filter { it.second.appName == "DRTV" }.forEach { (_, target) ->
            assertTrue(target.uri!!.startsWith("https://www.dr.dk/drtv/kanal/"))
        }
        assertEquals(listOf("1", "2", "10153", "6", "156", "12948", "695"), LiveTargets.channels.map { it.first })
        assertEquals("com.teracom.dk.boxerplay", LiveTargets.forChannel("695")!!.packageName)
    }
}
