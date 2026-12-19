package dk.simon.plexhome.ui.detail

import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.domain.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickInitialSeasonTest {

    private val specials = Season("s0", 0, "Specials", 3, 0, null)
    private val s1 = Season("s1", 1, "Sæson 1", 12, 12, null)
    private val s2 = Season("s2", 2, "Sæson 2", 18, 10, null)
    private val s3 = Season("s3", 3, "Sæson 3", 18, 0, null)
    private val seasons = listOf(specials, s1, s2, s3)

    private fun episode(season: Int) = MediaItem("e", MediaType.EPISODE, "Show", seasonNumber = season, episodeNumber = 1)

    @Test
    fun `requested season wins`() = assertEquals(s3, pickInitialSeason(seasons, 3, episode(2)))

    @Test
    fun `otherwise the season of the next episode`() = assertEquals(s2, pickInitialSeason(seasons, null, episode(2)))

    @Test
    fun `otherwise the first unfinished regular season, skipping specials`() =
        assertEquals(s2, pickInitialSeason(seasons, null, null))

    @Test
    fun `everything watched falls back to the first season`() {
        val done = listOf(s1, s2.copy(watchedCount = 18))
        assertEquals(s1, pickInitialSeason(done, null, null))
    }

    @Test
    fun `no seasons gives null`() = assertNull(pickInitialSeason(emptyList(), 1, null))
}
