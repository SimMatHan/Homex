package dk.simon.plexhome.ui.components

import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {

    @Test
    fun durations() {
        assertEquals("2 t 11 min", formatDuration(7_879_210))
        assertEquals("27 min", formatDuration(1_662_976))
        assertEquals("1 t", formatDuration(3_600_000))
        assertNull(formatDuration(null))
        assertNull(formatDuration(0))
    }

    @Test
    fun `remaining time for a movie in progress`() {
        val movie = MediaItem("1", MediaType.MOVIE, "M", durationMillis = 7_879_210, viewOffsetMillis = 320_539)
        assertEquals("2 t 5 min tilbage", formatRemaining(movie))
        assertNull(formatRemaining(movie.copy(viewOffsetMillis = null)))
    }

    @Test
    fun `meta line for movie and episode`() {
        val movie = MediaItem(
            "1", MediaType.MOVIE, "M", year = 2015, durationMillis = 7_879_210,
            contentRating = "dk/11", genres = listOf("Action", "Eventyr", "Sci-fi", "Thriller"),
        )
        assertEquals("2015  ·  2 t 11 min  ·  dk/11  ·  Action, Eventyr, Sci-fi", metaLine(movie))

        val episode = MediaItem("2", MediaType.EPISODE, "Show", seasonNumber = 2, episodeNumber = 12, durationMillis = 1_693_995)
        assertEquals("S2 · E12  ·  28 min", metaLine(episode))
    }
}
