package dk.simon.plexhome.recommend

import dk.simon.plexhome.domain.ExternalRating
import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.domain.RatingSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreFilterTest {

    private fun item(key: String, imdb: Double? = null, tmdb: Double? = null, type: MediaType = MediaType.SHOW) = MediaItem(
        key, type, key,
        genres = listOf("Drama"),
        externalRating = imdb?.let { ExternalRating(RatingSource.IMDB, it) } ?: tmdb?.let { ExternalRating(RatingSource.TMDB, it) },
    )

    @Test
    fun `a minimum keeps titles at or above it and drops unrated ones`() {
        assertTrue(item("a", imdb = 7.0).meetsScore(7.0))
        assertTrue(item("b", imdb = 8.4).meetsScore(7.0))
        assertFalse(item("c", imdb = 6.9).meetsScore(7.0))
        assertTrue(item("d", tmdb = 7.3).meetsScore(7.0)) // TMDB stands in when there is no IMDb score
        assertFalse(item("talkshow").meetsScore(7.0)) // no score at all
        assertTrue(item("talkshow").meetsScore(null)) // "Alle"
    }

    @Test
    fun `because-you-watched rows only contain titles above the minimum`() = runTest {
        val anchor = MediaItem("anchor", MediaType.SHOW, "Anchor", genres = listOf("Drama"), viewedLeafCount = 10, leafCount = 10, lastViewedAt = 100)
        val similar = listOf(item("good1", 8.1), item("good2", 7.5), item("bad", 5.2), item("unrated"), item("good3", 7.0), item("good4", 9.0))
        val source = object : RecommendationSource {
            override suspend fun libraries() = emptyList<Library>()
            override suspend fun watched(library: Library) = emptyList<MediaItem>()
            override suspend fun candidates(library: Library) = emptyList<MediaItem>()
            override suspend fun inProgress() = emptyList<MediaItem>()
            override suspend fun related(item: MediaItem) = similar
        }
        val profile = TasteProfile.build(listOf(anchor), nowSeconds = 100)

        val rows = BecauseYouWatched.rows(source, profile, exclude = emptySet(), minScore = 7.0)

        assertEquals(setOf("good1", "good2", "good3", "good4"), rows.single().entries.map { it.item.ratingKey }.toSet())
        val all = BecauseYouWatched.rows(source, profile, exclude = emptySet(), minScore = null)
        assertEquals(6, all.single().entries.size)
    }
}
