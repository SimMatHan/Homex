package dk.simon.plexhome.recommend

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerResponse
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.PmsApiProvider
import dk.simon.plexhome.data.pms.toMediaItem
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.recommend.popular.MatchedTitle
import dk.simon.plexhome.recommend.popular.PopularKind
import dk.simon.plexhome.recommend.popular.PopularSource
import dk.simon.plexhome.recommend.popular.PopularTitle
import dk.simon.plexhome.recommend.popular.PopularType
import dk.simon.plexhome.recommend.popular.PopularityRecommender
import dk.simon.plexhome.recommend.popular.TmdbApi
import dk.simon.plexhome.recommend.popular.TmdbServiceList
import dk.simon.plexhome.recommend.popular.DanishService
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.LocalDate

class HomeRecommendationsTest {

    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun related(fixture: String) = Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read(fixture))
        .mediaContainer.hubs.filter { it.hubIdentifier!!.endsWith(".similar") }.flatMap { it.metadata }.map { it.toMediaItem() }

    private fun item(key: String, title: String = key, genres: List<String> = listOf("Drama"), cast: List<String> = emptyList(), rating: Double? = null) =
        MediaItem(key, MediaType.MOVIE, title, genres = genres, cast = cast, audienceRating = rating)

    private fun matched(item: MediaItem, source: PopularSource, rank: Int, kind: PopularKind = PopularKind.NOW) =
        MatchedTitle(PopularTitle(item.title, PopularType.MOVIE, source, rank, kind = kind), item)

    // ---- TMDB best rated per service ----

    @Test
    fun `best rated lists sort by rating with a vote threshold and no date limit`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("tmdb_discover_top_rated_tv.json")).build())
        val api = Retrofit.Builder().baseUrl(server.url("/3/"))
            .addConverterFactory(Fixtures.json.asConverterFactory("application/json".toMediaType()))
            .build().create(TmdbApi::class.java)
        val list = TmdbServiceList(api, DanishService.HBO, PopularType.SHOW, { LocalDate.of(2026, 12, 19) }, size = 20, kind = PopularKind.ALL_TIME)

        val titles = list.fetch()

        val url = server.takeRequest().url
        assertEquals("vote_average.desc", url.queryParameter("sort_by"))
        assertEquals("300", url.queryParameter("vote_count.gte"))
        assertNull(url.queryParameter("first_air_date.gte"))
        assertEquals("1899", url.queryParameter("with_watch_providers"))
        assertEquals("Chernobyl", titles.first().title)
        assertEquals(PopularKind.ALL_TIME, titles.first().kind)
        assertEquals("Topbedømt på HBO Max", titles.first().reason)
    }

    // ---- Service shelves ----

    @Test
    fun `netflix top 10 and netflix lists form one netflix shelf, small shelves are dropped`() {
        val netflix = (1..6).map { matched(item("n$it"), PopularSource.NETFLIX, it) } +
            matched(item("t1"), PopularSource.NETFLIX_TOP10, 1)
        val hbo = (1..3).map { matched(item("h$it"), PopularSource.HBO, it) }

        val shelves = PopularityRecommender.shelves(netflix + hbo, TasteProfile.build(emptyList(), 0))

        assertEquals(1, shelves.size)
        assertEquals(PopularSource.NETFLIX, shelves.single().service)
        val first = shelves.single().entries.first()
        assertEquals("t1", first.item.ratingKey) // Top 10 nr. 1 leads
        assertEquals("Nr. 1 blandt film", first.reason)
        assertEquals(1, first.top10Rank)
        assertEquals("Netflix", first.service)
    }

    @Test
    fun `best rated titles get a rating caption and rank after popular-now titles`() {
        val now = (1..4).map { matched(item("now$it"), PopularSource.VIAPLAY, it) }
        val classic = matched(item("classic", rating = 8.6), PopularSource.VIAPLAY, 1, PopularKind.ALL_TIME)

        val shelf = PopularityRecommender.shelves(now + classic, TasteProfile.build(emptyList(), 0)).single()

        assertEquals("Topbedømt · ★ 8,6", shelf.entries.single { it.item.ratingKey == "classic" }.reason)
        assertEquals("now1", shelf.entries.first().item.ratingKey)
    }

    // ---- "Fordi du så X" ----

    @Test
    fun `plex similar titles are re-ranked, seen ones dropped, captions explain the link`() {
        val similar = related("pms_related_show.json")
        val anchor = MediaItem("11687", MediaType.SHOW, "Silicon Valley", genres = listOf("Comedy"), cast = similar.first().cast.take(1))
        val seen = similar[1].ratingKey

        val rows = BecauseYouWatched.rank(anchor, similar, TasteProfile.build(emptyList(), 0), exclude = setOf(seen))

        assertTrue(rows.isNotEmpty())
        assertFalse(rows.any { it.item.ratingKey == seen || it.item.ratingKey == anchor.ratingKey })
        val withSharedActor = rows.single { it.item.ratingKey == similar.first().ratingKey }
        assertTrue(withSharedActor.reason, withSharedActor.reason.startsWith("Også med "))
    }

    @Test
    fun `anchors are the best show and the best movie`() {
        val show = MediaItem("s", MediaType.SHOW, "Show", viewedLeafCount = 10, leafCount = 10, lastViewedAt = 100)
        val movie = MediaItem("m", MediaType.MOVIE, "Movie", viewCount = 1, lastViewedAt = 50)
        val movie2 = MediaItem("m2", MediaType.MOVIE, "Movie 2", viewCount = 1, lastViewedAt = 100)
        val profile = TasteProfile.build(listOf(movie, movie2, show), nowSeconds = 100)

        assertEquals(listOf("s", "m2"), BecauseYouWatched.anchors(profile).map { it.ratingKey })
    }

    @Test
    fun `related only keeps the similar hubs, not more-with-actor`() = runTest {
        server.enqueue(MockResponse.Builder().body(Fixtures.read("pms_related_movie.json")).build())
        val config = ServerConfig("S", "id", server.url("/").toString(), "tok", ConnectionKind.REMOTE)
        val repo = LibraryRepository(PmsApiProvider(OkHttpClient(), Fixtures.json).forServer(config))

        val items = repo.related("254091")

        assertEquals("/library/metadata/254091/related", server.takeRequest().url.encodedPath)
        assertEquals(related("pms_related_movie.json").map { it.ratingKey }, items.map { it.ratingKey })
    }

    // ---- Match ----

    @Test
    fun `match is relative to the best fit and absent without history`() {
        val watched = MediaItem("w", MediaType.MOVIE, "Heat", genres = listOf("Crime", "Thriller"), viewCount = 1, lastViewedAt = 1)
        val profile = TasteProfile.build(listOf(watched), nowSeconds = 1)
        val recs = listOf(item("crime", genres = listOf("Crime", "Thriller")), item("kids", genres = listOf("Kids")))
            .map { Recommendation(it, 0.0, "") }

        val matched = withMatch(recs, profile)

        assertEquals(98, matched.first().match)
        assertTrue(matched.last().match!! < matched.first().match!!)
        assertNull(withMatch(recs, TasteProfile.build(emptyList(), 0)).first().match)
    }
}

class HomeRowOrderTest {
    private fun rec(key: String, top10: Int? = null) =
        Recommendation(MediaItem(key, MediaType.MOVIE, key), 0.0, "", top10Rank = top10)

    @Test
    fun `top 10s first, then because-rows and shelves alternate`() {
        val home = HomeRecommendations(
            forYou = listOf(rec("a", 1), rec("b", 2), rec("c")),
            shelves = listOf(PopularSource.NETFLIX, PopularSource.HBO, PopularSource.VIAPLAY).map { ServiceShelf(it, listOf(rec("x"))) },
            because = listOf("s1", "s2").map { BecauseRow(MediaItem(it, MediaType.SHOW, it), listOf(rec("y"))) },
        )

        val ids = dk.simon.plexhome.ui.home.HomeViewModel.recommendationRows(home).map { it.id }

        assertEquals(
            listOf("top10-movies", "because-s1", "service-NETFLIX", "service-HBO", "because-s2", "service-VIAPLAY"),
            ids,
        )
    }
}
