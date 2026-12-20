package dk.simon.plexhome.playback.internal

import dk.simon.plexhome.data.model.MediaContainerDto
import dk.simon.plexhome.data.model.MediaContainerResponse
import dk.simon.plexhome.data.model.MetadataDto
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.PmsApi
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeAfterTest {

    private fun ep(key: String, season: Int, index: Int) = MetadataDto(
        ratingKey = key, type = "episode", title = "E$index", index = index, parentIndex = season,
        parentRatingKey = "s$season", grandparentRatingKey = "show",
    )

    private fun season(n: Int) = MetadataDto(ratingKey = "s$n", type = "season", title = "Sæson $n", index = n)

    private val children = mapOf(
        "show" to listOf(season(1), season(2)),
        "s1" to listOf(ep("e11", 1, 1), ep("e12", 1, 2)),
        "s2" to listOf(ep("e21", 2, 1)),
    )

    private val api = object : PmsApi {
        private fun c(list: List<MetadataDto>) = MediaContainerResponse(MediaContainerDto(metadata = list))
        override suspend fun children(ratingKey: String) = c(children[ratingKey].orEmpty())
        override suspend fun sections() = error("unused")
        override suspend fun continueWatching(size: Int) = error("unused")
        override suspend fun onDeck(size: Int) = error("unused")
        override suspend fun recentlyAdded(start: Int, size: Int) = error("unused")
        override suspend fun sectionItems(sectionId: String, sort: String, start: Int, size: Int) = error("unused")
        override suspend fun metadata(ratingKey: String, includeOnDeck: Int?) = error("unused")
        override suspend fun playbackMetadata(ratingKey: String, includeMarkers: Int) = error("unused")
        override suspend fun timeline(ratingKey: String, key: String, state: String, timeMillis: Long, durationMillis: Long, identifier: String) = error("unused")
        override suspend fun scrobble(ratingKey: String, identifier: String) = error("unused")
        override suspend fun filteredSectionItems(sectionId: String, filters: Map<String, String>, start: Int, size: Int) = error("unused")
        override suspend fun itemsByGuid(guid: String) = error("unused")
        override suspend fun search(query: String, limit: Int) = error("unused")
        override suspend fun allItems(type: Int, filters: Map<String, String>, start: Int, size: Int) = error("unused")
        override suspend fun sectionGenres(sectionId: String) = error("unused")
        override suspend fun related(ratingKey: String, count: Int) = error("unused")
        override suspend fun removeFromContinueWatching(ratingKey: String) = error("unused")
        override suspend fun stopTranscode(session: String) = error("unused")
    }

    private val repo = LibraryRepository(api)

    private fun item(key: String, season: Int) =
        MediaItem(key, MediaType.EPISODE, "Show", seasonNumber = season, seasonRatingKey = "s$season", showRatingKey = "show")

    @Test
    fun `next episode in the same season`() = runTest {
        assertEquals("e12", repo.episodeAfter(item("e11", 1))?.ratingKey)
    }

    @Test
    fun `last episode of a season continues with the next season`() = runTest {
        assertEquals("e21", repo.episodeAfter(item("e12", 1))?.ratingKey)
    }

    @Test
    fun `last episode of the show has no next`() = runTest {
        assertNull(repo.episodeAfter(item("e21", 2)))
    }
}
