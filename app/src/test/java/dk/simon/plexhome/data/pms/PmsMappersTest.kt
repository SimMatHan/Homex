package dk.simon.plexhome.data.pms

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerDto
import dk.simon.plexhome.data.model.MediaContainerResponse
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PmsMappersTest {

    private fun container(name: String): MediaContainerDto =
        Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read(name)).mediaContainer

    @Test
    fun `continue watching maps next-up episode, movie in progress and episode in progress`() {
        val items = container("pms_hubs_continue_watching.json").hubs.single().metadata.map { it.toMediaItem() }

        val nextUp = items[0]
        assertEquals(MediaType.EPISODE, nextUp.type)
        assertEquals("show title is the main title", "Silicon Valley", nextUp.title)
        assertEquals("The Blood Boy", nextUp.episodeTitle)
        assertEquals("S4 · E5", nextUp.episodeLabel)
        assertEquals("11687", nextUp.showRatingKey)
        assertEquals("episode posters use the show poster", "/library/metadata/11687/thumb/1791360389", nextUp.posterPath)
        assertEquals("/library/metadata/11724/thumb/1790929119", nextUp.landscapePath)
        assertNull("not started yet", nextUp.progress)

        val movie = items[1]
        assertEquals(MediaType.MOVIE, movie.type)
        assertEquals(320539f / 7879210f, movie.progress!!, 0.0001f)
        assertFalse(movie.isWatched)

        val episode = items[2]
        assertEquals("42229", episode.showRatingKey)
        assertEquals(2, episode.seasonNumber)
        assertEquals(12, episode.episodeNumber)
        assertNotNull(episode.progress)
    }

    @Test
    fun `recently added seasons show their show title and open the show`() {
        val items = container("pms_library_recently_added.json").metadata.map { it.toMediaItem() }

        val season = items.first()
        assertEquals(MediaType.SEASON, season.type)
        assertEquals("Boksen Danmark", season.title)
        assertEquals("Sæson 2", season.episodeTitle)
        assertEquals("166815", season.showRatingKey)
        assertEquals(2, season.seasonNumber)
        assertEquals("/library/metadata/255124/thumb/1797668019", season.posterPath)

        assertEquals(listOf(MediaType.SEASON, MediaType.MOVIE, MediaType.MOVIE, MediaType.SEASON, MediaType.MOVIE), items.map { it.type })
    }

    @Test
    fun `movie detail exposes genres, external guids and resume position`() {
        val movie = container("pms_metadata_movie.json").metadata.single().toMediaItem()

        assertEquals("The Hunger Games: Mockingjay - Part 2", movie.title)
        assertEquals(2015, movie.year)
        assertEquals(listOf("Action", "Eventyr", "Sci-fi", "Thriller"), movie.genres)
        assertTrue("imdb://tt1951266" in movie.guids)
        assertTrue("tmdb://131634" in movie.guids)
        assertEquals(320539L, movie.viewOffsetMillis)
        assertEquals("dk/11", movie.contentRating)
    }

    @Test
    fun `show with includeOnDeck carries the next episode`() {
        val show = container("pms_metadata_show_ondeck.json").metadata.single().toMediaItem()

        assertEquals(MediaType.SHOW, show.type)
        assertEquals("Sex & the City", show.title)
        assertEquals(94, show.leafCount)
        assertFalse(show.isWatched)
        val onDeck = requireNotNull(show.onDeck)
        assertEquals("42255", onDeck.ratingKey)
        assertEquals(2, onDeck.seasonNumber)
        assertEquals(12, onDeck.episodeNumber)
    }

    @Test
    fun `seasons and episodes map from children`() {
        val seasons = container("pms_metadata_show_seasons.json").metadata.map { it.toSeason() }
        assertEquals((1..6).toList(), seasons.map { it.number })
        assertEquals(12, seasons[0].watchedCount)
        assertEquals(18, seasons[1].episodeCount)

        val episodes = container("pms_metadata_season_episodes.json").metadata.map { it.toMediaItem() }
        assertEquals(listOf(1, 2, 3, 4), episodes.map { it.episodeNumber })
        assertTrue(episodes.all { it.isWatched })
    }

    @Test
    fun `sections map to movie and show libraries`() {
        val libraries = container("pms_library_sections.json").directories.map { it.toLibrary() }
        assertEquals(8, libraries.size)
        assertEquals(5, libraries.count { it.type == LibraryType.MOVIE })
        assertEquals(3, libraries.count { it.type == LibraryType.SHOW })
    }

    @Test
    fun `numeric rating keys are accepted as strings`() {
        val json = """{"MediaContainer":{"Metadata":[{"ratingKey":42,"type":"episode","grandparentRatingKey":7}]}}"""
        val item = Fixtures.json.decodeFromString<MediaContainerResponse>(json).mediaContainer.metadata.single().toMediaItem()
        assertEquals("42", item.ratingKey)
        assertEquals("7", item.showRatingKey)
    }
}
