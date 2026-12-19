@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package dk.simon.plexhome.recommend

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerResponse
import dk.simon.plexhome.data.pms.toMediaItem
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationTest {

    /** Shortly after the most recent lastViewedAt in the recorded fixtures (Dec 2026). */
    private val now = 1_797_680_000L

    private fun items(fixture: String): List<MediaItem> =
        Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read(fixture))
            .mediaContainer.metadata.map { it.toMediaItem() }

    private val watched by lazy { items("pms_watched_movies.json") + items("pms_watched_shows.json") }
    private val candidates by lazy { items("pms_unwatched_movies.json") + items("pms_unwatched_shows.json") }

    @Test
    fun `danish and english genre tags map to the same key`() {
        assertEquals("adventure", Genres.canonical("Eventyr"))
        assertEquals("adventure", Genres.canonical("Adventure"))
        assertEquals("reality", Genres.canonical("Virkelighed "))
        assertEquals("crime", Genres.canonical("Kriminalitet"))
        assertEquals("scifi", Genres.canonical("Sci-fi og Fantasy"))
        assertEquals(listOf("comedy", "drama"), Genres.canonical(listOf("Komedie", "Drama", "Comedy")))
    }

    @Test
    fun `recent and finished titles weigh most`() {
        val fresh = MediaItem("1", MediaType.MOVIE, "A", viewCount = 1, lastViewedAt = now)
        val sixtyDaysOld = fresh.copy(lastViewedAt = now - 60 * 86_400)
        val started = fresh.copy(viewOffsetMillis = 1_000, durationMillis = 10_000)
        val halfShow = MediaItem("2", MediaType.SHOW, "S", leafCount = 10, viewedLeafCount = 5, lastViewedAt = now)

        assertEquals(1.0, TasteProfile.weight(fresh, now), 1e-9)
        assertEquals("half-life of 60 days", 0.5, TasteProfile.weight(sixtyDaysOld, now), 1e-9)
        assertEquals(0.5, TasteProfile.weight(started, now), 1e-9)
        assertEquals(0.5, TasteProfile.weight(halfShow, now), 1e-9)
    }

    @Test
    fun `profile from real history is led by comedy and drama`() {
        val profile = TasteProfile.build(watched, now)

        val top = profile.genres.entries.sortedByDescending { it.value }.take(2).map { it.key }.toSet()
        assertEquals(setOf("comedy", "drama"), top)
        assertEquals(1.0, profile.genres.values.max(), 1e-9)
        assertEquals(18, profile.sources.size)
    }

    @Test
    fun `ranking explains itself with a watched title and never repeats a candidate`() {
        val profile = TasteProfile.build(watched, now)
        val recs = RuleBasedScorer.rank(candidates, profile, limit = 20)

        assertEquals(20, recs.size)
        assertEquals(recs.size, recs.map { it.item.ratingKey }.distinct().size)
        // "29" is a comedy-drama; explained by the recent comedy-drama watched furthest
        // (Silicon Valley 32/53 episodes outweighs Sex & the City 22/94, both watched today).
        val show29 = recs.first { it.item.title == "29" }
        assertEquals("Fordi du så Silicon Valley", show29.reason)
        // The Godfather (crime, drama) is explained by a recent crime drama.
        val godfather = recs.first { it.item.title == "The Godfather" }
        assertTrue(godfather.reason, godfather.reason in setOf("Fordi du så MobLand", "Fordi du så Slow Horses"))
        // A 10/10-rated documentary unrelated to the history must not outrank it (or not appear at all).
        val docIndex = recs.indexOfFirst { it.item.title == "Verstappen: Lion Unleashed" }
        assertTrue(docIndex == -1 || recs.indexOf(show29) < docIndex)
    }

    @Test
    fun `reasons are spread over several watched titles`() {
        val recs = RuleBasedScorer.rank(candidates, TasteProfile.build(watched, now), limit = 20)
        val reasons = recs.map { it.reason }.filter { it.startsWith("Fordi du så") }
        val mostUsed = reasons.groupingBy { it }.eachCount().values.max()
        assertTrue("one title explains $mostUsed of ${reasons.size}", mostUsed <= reasons.size / 2)
        assertTrue(reasons.distinct().size >= 4)
    }

    @Test
    fun `shared director outweighs an unrelated high rating`() {
        val watchedFilm = MediaItem(
            "w", MediaType.MOVIE, "Deadpool 2", genres = listOf("Action"), directors = listOf("David Leitch"),
            viewCount = 1, lastViewedAt = now,
        )
        val sameDirector = MediaItem("a", MediaType.MOVIE, "Bullet Train", genres = listOf("Action"), directors = listOf("David Leitch"), audienceRating = 7.0)
        val unrelated = MediaItem("b", MediaType.MOVIE, "Doc", genres = listOf("Documentary"), audienceRating = 10.0)

        val recs = RuleBasedScorer.rank(listOf(unrelated, sameDirector), TasteProfile.build(listOf(watchedFilm), now))

        assertEquals("Bullet Train", recs.first().item.title)
        assertEquals("Fordi du så Deadpool 2", recs.first().reason)
    }

    @Test
    fun `never more than three of the same main genre in a row`() {
        fun rec(key: String, genre: String, score: Double) =
            Recommendation(MediaItem(key, MediaType.MOVIE, key, genres = listOf(genre)), score, "")
        val sorted = listOf(
            rec("c1", "Komedie", 9.0), rec("c2", "Comedy", 8.0), rec("c3", "Komedie", 7.0),
            rec("c4", "Komedie", 6.0), rec("d1", "Drama", 5.0), rec("c5", "Komedie", 4.0),
        )

        val result = RuleBasedScorer.diversify(sorted, limit = 6).map { it.item.ratingKey }

        assertEquals(listOf("c1", "c2", "c3", "d1", "c4", "c5"), result)
    }

    private class FakeSource(
        private val watched: List<MediaItem>,
        private val candidates: List<MediaItem>,
        private val inProgress: List<MediaItem> = emptyList(),
    ) : RecommendationSource {
        var calls = 0
        private val lib = Library("1", "Alt", LibraryType.MOVIE)
        override suspend fun libraries() = listOf(lib).also { calls++ }
        override suspend fun watched(library: Library) = watched
        override suspend fun candidates(library: Library) = candidates
        override suspend fun inProgress() = inProgress
    }

    @Test
    fun `recommender excludes watched and in-progress titles, including shows being watched`() = runTest {
        val inProgressEpisode = MediaItem("ep", MediaType.EPISODE, "29", showRatingKey = "13738")
        val source = FakeSource(watched, candidates + watched.first(), listOf(inProgressEpisode))

        val recs = RuleBasedRecommender(source, clock = { now * 1000 }).recommend(30)
        val keys = recs.map { it.item.ratingKey }.toSet()

        assertFalse("watched movie", watched.first().ratingKey in keys)
        assertFalse("show with an episode in progress", "13738" in keys)
        assertTrue(recs.isNotEmpty())
    }

    @Test
    fun `no history gives no recommendations`() = runTest {
        assertTrue(RuleBasedRecommender(FakeSource(emptyList(), candidates), clock = { now * 1000 }).recommend().isEmpty())
    }

    @Test
    fun `results are cached for six hours`() = runTest {
        var clockMillis = now * 1000
        val source = FakeSource(watched, candidates)
        val recommender = RuleBasedRecommender(source, clock = { clockMillis })

        recommender.recommend()
        clockMillis += 60 * 60 * 1000L
        recommender.recommend()
        assertEquals(1, source.calls)

        clockMillis += 6 * 60 * 60 * 1000L
        recommender.recommend()
        assertEquals(2, source.calls)
    }
}
