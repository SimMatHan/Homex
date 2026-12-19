package dk.simon.plexhome.playback

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class WatchLinkResolverTest {

    private val server = MockWebServer()
    private lateinit var resolver: WatchLinkResolver

    @Before
    fun setUp() {
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(Fixtures.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MetadataProviderApi::class.java)
        resolver = WatchLinkResolver(api)
    }

    @After
    fun tearDown() = server.close()

    private fun enqueue(fixture: String) = server.enqueue(MockResponse.Builder().body(Fixtures.read(fixture)).build())

    @Test
    fun `movie resolves via imdb guid to its public page and is cached`() = runTest {
        enqueue("metadata_provider_matches_movie.json")
        val guids = listOf("plex://movie/x", "imdb://tt1951266", "tmdb://131634")

        val url = resolver.publicPageUrl(guids, MediaType.MOVIE)
        val again = resolver.publicPageUrl(guids, MediaType.MOVIE)

        assertEquals("https://watch.plex.tv/movie/the-hunger-games-mockingjay-part-2-2015", url)
        assertEquals(url, again)
        val request = server.takeRequest()
        assertEquals("/library/metadata/matches", request.url.encodedPath)
        assertEquals("imdb://tt1951266", request.url.queryParameter("guid"))
        assertEquals("1", request.url.queryParameter("type"))
        assertEquals("second call served from cache", 1, server.requestCount)
    }

    @Test
    fun `shows use type 2`() = runTest {
        enqueue("metadata_provider_matches_show.json")

        val url = resolver.publicPageUrl(listOf("imdb://tt0159206"), MediaType.SHOW)

        assertEquals("https://watch.plex.tv/show/sex-and-the-city", url)
        assertEquals("2", server.takeRequest().url.queryParameter("type"))
    }

    @Test
    fun `no external ids means no link and no request`() = runTest {
        assertNull(resolver.publicPageUrl(listOf("plex://movie/abc"), MediaType.MOVIE))
        assertEquals(0, server.requestCount)
    }
}
