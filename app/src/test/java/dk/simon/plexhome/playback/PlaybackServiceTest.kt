package dk.simon.plexhome.playback

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerDto
import dk.simon.plexhome.data.model.MediaContainerResponse
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.PmsApi
import dk.simon.plexhome.data.pms.toMediaItem
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.ui.debug.pickCandidates
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackServiceTest {

    private val server = ServerConfig("S", "mid", "https://remote", "tok", ConnectionKind.REMOTE)

    private fun fixture(name: String) = Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read(name))
    private val empty = MediaContainerResponse(MediaContainerDto())

    /** Serves the recorded show (on-deck S2E12 = 42255), its seasons and season-1 episodes. */
    private inner class FakeApi : PmsApi {
        val metadataCalls = mutableListOf<String>()
        override suspend fun sections() = empty
        override suspend fun continueWatching(size: Int) = fixture("pms_hubs_continue_watching.json")
        override suspend fun onDeck(size: Int) = empty
        override suspend fun recentlyAdded(start: Int, size: Int) = fixture("pms_library_recently_added.json")
        override suspend fun sectionItems(sectionId: String, sort: String, start: Int, size: Int) = empty
        override suspend fun metadata(ratingKey: String, includeOnDeck: Int?): MediaContainerResponse {
            metadataCalls += ratingKey
            return when (ratingKey) {
                "42229" -> fixture("pms_metadata_show_ondeck.json")
                "250741" -> fixture("pms_metadata_movie.json")
                // The on-deck episode itself: reuse the continue-watching entry for 42255.
                "42255" -> MediaContainerResponse(
                    MediaContainerDto(metadata = fixture("pms_hubs_continue_watching.json").mediaContainer.hubs[0].metadata.filter { it.ratingKey == "42255" }),
                )
                else -> empty
            }
        }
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
        override suspend fun children(ratingKey: String) = when (ratingKey) {
            "42229" -> fixture("pms_metadata_show_seasons.json")
            "42230" -> fixture("pms_metadata_season_episodes.json")
            else -> empty
        }
    }

    private class FakeLauncher(
        override val strategy: PlaybackStrategy,
        private val result: (PlayRequest) -> LaunchResult,
    ) : PlaybackLauncher {
        val requests = mutableListOf<PlayRequest>()
        override suspend fun launch(request: PlayRequest, server: ServerConfig) = result(request).also { requests += request }
    }

    private fun service(api: PmsApi, vararg launchers: PlaybackLauncher) =
        PlaybackService(launchers.associateBy { it.strategy }, { LibraryRepository(api) }, { server })

    @Test
    fun `show plays its on-deck episode with the fresh resume position`() = runTest {
        val api = FakeApi()
        val deepLink = FakeLauncher(PlaybackStrategy.PLEX_DEEP_LINK) { LaunchResult.Launched(PlaybackStrategy.PLEX_DEEP_LINK, "ok") }

        val outcome = service(api, deepLink).play(
            MediaItem("42229", MediaType.SHOW, "Sex & the City"),
            fromStart = false,
            chain = listOf(PlaybackStrategy.PLEX_DEEP_LINK),
        )

        assertEquals("42255", outcome.played?.ratingKey)
        assertEquals(1479L, deepLink.requests.single().offsetSeconds)
        assertEquals(listOf("42229", "42255"), api.metadataCalls)
    }

    @Test
    fun `chain stops at the first strategy that launches`() = runTest {
        val unavailable = FakeLauncher(PlaybackStrategy.PLEX_DEEP_LINK) { LaunchResult.Unavailable(PlaybackStrategy.PLEX_DEEP_LINK, "no app") }
        val watch = FakeLauncher(PlaybackStrategy.WATCH_LINK) { LaunchResult.Launched(PlaybackStrategy.WATCH_LINK, "opened") }
        val internal = FakeLauncher(PlaybackStrategy.INTERNAL_PLAYER) { error("must not be reached") }

        val outcome = service(FakeApi(), unavailable, watch, internal).play(
            MediaItem("250741", MediaType.MOVIE, "M"),
            fromStart = true,
            chain = listOf(PlaybackStrategy.PLEX_DEEP_LINK, PlaybackStrategy.WATCH_LINK, PlaybackStrategy.INTERNAL_PLAYER),
        )

        assertEquals(listOf(PlaybackStrategy.PLEX_DEEP_LINK, PlaybackStrategy.WATCH_LINK), outcome.attempts.map { it.strategy })
        assertEquals(PlaybackStrategy.WATCH_LINK, outcome.launched?.strategy)
        assertEquals(0L, watch.requests.single().offsetSeconds)
    }

    @Test
    fun `a crashing strategy counts as unavailable`() = runTest {
        val broken = FakeLauncher(PlaybackStrategy.PLEX_DEEP_LINK) { throw IllegalStateException("boom") }
        val outcome = service(FakeApi(), broken).play(
            MediaItem("250741", MediaType.MOVIE, "M"), false, listOf(PlaybackStrategy.PLEX_DEEP_LINK),
        )
        assertEquals(LaunchResult.Unavailable(PlaybackStrategy.PLEX_DEEP_LINK, "boom"), outcome.attempts.single())
        assertNull(outcome.launched)
    }

    @Test
    fun `season without progress plays its first unwatched episode, else the first`() = runTest {
        val svc = service(FakeApi())
        // All recorded season-1 episodes are watched, so the first one is chosen.
        assertEquals("42231", svc.resolvePlayable(MediaItem("42230", MediaType.SEASON, "S1"))?.ratingKey)
    }

    @Test
    fun `hand-off test offers in-progress movie and episode, next-up episode and a show`() {
        val items = Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read("pms_hubs_continue_watching.json"))
            .mediaContainer.hubs[0].metadata.map { it.toMediaItem() } +
            Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read("pms_library_recently_added.json"))
                .mediaContainer.metadata.map { it.toMediaItem() }

        val picks = pickCandidates(items)

        assertEquals(listOf("250741", "42255", "11724", "255102", "166815"), picks.map { it.ratingKey })
        assertEquals(MediaType.SHOW, picks.last().type)
    }
}
