package dk.simon.plexhome.data.pms

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerResponse
import dk.simon.plexhome.domain.ExternalRating
import dk.simon.plexhome.domain.RatingSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingsTest {

    private fun items(fixture: String) = Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read(fixture))
        .mediaContainer.let { c -> c.metadata + c.hubs.flatMap { it.metadata } }
        .map { it.toMediaItem() }

    @Test
    fun `full show metadata gives IMDb even though the library agent scores with TMDB`() {
        val show = items("pms_metadata_show_ondeck.json").first() // Sex & the City: audienceRatingImage = themoviedb
        assertEquals(ExternalRating(RatingSource.IMDB, 7.4), show.externalRating)
        assertEquals(70, show.criticScore) // Rotten Tomatoes critics 7.0 → 70 %
    }

    @Test
    fun `movie metadata gives IMDb and Rotten Tomatoes`() {
        val movie = items("pms_metadata_movie.json").first()
        assertEquals(ExternalRating(RatingSource.IMDB, 6.6), movie.externalRating)
        assertEquals(70, movie.criticScore)
    }

    @Test
    fun `list items use the list score with its own source`() {
        val shows = items("pms_section_all_shows.json")
        assertEquals(ExternalRating(RatingSource.TMDB, 7.1), shows.first().externalRating)
        assertNull(shows.first().criticScore)
        val movies = items("pms_section_all_movies.json")
        assertEquals(ExternalRating(RatingSource.IMDB, 8.0), movies.first().externalRating)
    }

    @Test
    fun `the similar-titles hub carries IMDb for shows`() {
        // Only the *.similar hub is used for "Fordi du så"; it has the full Rating list.
        val related = Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read("pms_related_show.json"))
            .mediaContainer.hubs.single { it.hubIdentifier!!.endsWith(".similar") }.metadata.map { it.toMediaItem() }
        val rated = related.filter { it.externalRating != null }
        assertTrue(rated.isNotEmpty())
        // Shows score with TMDB in lists, but the related hub has their IMDb rating too.
        assertTrue(rated.all { it.externalRating!!.source == RatingSource.IMDB })
    }
}
