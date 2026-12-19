package dk.simon.plexhome.integration

import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchNextEntryTest {

    private val now = 1_797_680_000_000L
    private val movie = MediaItem(
        "250741", MediaType.MOVIE, "The Hunger Games", durationMillis = 7_879_210,
        viewOffsetMillis = 322_569, lastViewedAt = 1_797_000_000,
    )

    @Test
    fun `movie in progress becomes a continue entry with deep link and position`() {
        val entry = WatchNextEntry.from(movie, "https://poster", now)!!

        assertEquals("plexhome://play/250741", entry.intentUri)
        assertEquals(322_569L, entry.positionMillis)
        assertEquals(7_879_210L, entry.durationMillis)
        assertEquals("last watched time from Plex, in millis", 1_797_000_000_000L, entry.lastEngagementMillis)
        assertEquals(false, entry.isEpisode)
    }

    @Test
    fun `episode keeps season, episode and episode title`() {
        val episode = MediaItem(
            "42255", MediaType.EPISODE, "Sex & the City", episodeTitle = "La Douleur Exquise!",
            seasonNumber = 2, episodeNumber = 12, durationMillis = 1_693_995, viewOffsetMillis = 1_479_000,
        )
        val entry = WatchNextEntry.from(episode, null, now)!!
        assertTrue(entry.isEpisode)
        assertEquals(2, entry.seasonNumber)
        assertEquals(12, entry.episodeNumber)
        assertEquals("La Douleur Exquise!", entry.episodeTitle)
        assertEquals("no Plex lastViewedAt: now", now, entry.lastEngagementMillis)
    }

    @Test
    fun `not started, barely started, finished, shows and seasons are left out`() {
        assertNull("next-up episode without position", WatchNextEntry.from(movie.copy(viewOffsetMillis = null), null, now))
        assertNull("under a minute", WatchNextEntry.from(movie.copy(viewOffsetMillis = 30_000), null, now))
        assertNull("90 % = watched", WatchNextEntry.from(movie.copy(viewOffsetMillis = 7_200_000), null, now))
        assertNull(WatchNextEntry.from(movie.copy(type = MediaType.SHOW), null, now))
        assertNotNull(WatchNextEntry.from(movie, null, now))
    }

    @Test
    fun `external poster carries the token for the launcher, normal urls do not`() {
        val urls = ImageUrls("https://server:46637")
        val external = urls.externalPoster("/library/metadata/1/thumb/2", "srv-token", landscape = false)!!.toHttpUrl()

        assertEquals("srv-token", external.queryParameter("X-Plex-Token"))
        assertEquals("200", external.queryParameter("width"))
        assertNull(urls.poster("/library/metadata/1/thumb/2")!!.toHttpUrl().queryParameter("X-Plex-Token"))
    }
}
