package dk.simon.plexhome.playback

import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchersTest {

    private val machineId = "0123456789abcdef0123456789abcdef01234567"
    private val server = ServerConfig("S", machineId, "https://remote:46637", "tok", ConnectionKind.REMOTE)
    private val movie = MediaItem("250741", MediaType.MOVIE, "The Hunger Games", viewOffsetMillis = 320_539)

    private class RecordingStarter(private val outcome: StartOutcome = StartOutcome.Started) : IntentStarter {
        val started = mutableListOf<IntentSpec>()
        override fun start(spec: IntentSpec): StartOutcome = outcome.also { started += spec }
    }

    @Test
    fun `deep link resumes at the saved position in whole seconds`() {
        val spec = PlexDeepLinkLauncher.spec(PlayRequest(movie, fromStart = false), machineId)

        assertEquals(
            // The exact form verified on the Chromecast with Plex 2026.24.1.
            "plex://watch/video?uri=server%3A%2F%2F$machineId%2Fcom.plexapp.plugins.library%2Flibrary%2Fmetadata%2F250741&offset=320",
            spec.uri,
        )
        assertEquals("com.plexapp.android", spec.packageName)
        assertEquals("android.intent.action.VIEW", spec.action)
    }

    @Test
    fun `play from start sends offset zero`() {
        val spec = PlexDeepLinkLauncher.spec(PlayRequest(movie, fromStart = true), machineId)
        assertTrue(spec.uri.endsWith("&offset=0"))
    }

    @Test
    fun `legacy intent matches the original brief`() {
        val spec = PlexLegacyIntentLauncher.spec(PlayRequest(movie, false), machineId, startPlayback = true)
        assertEquals("plex://server://$machineId/com.plexapp.plugins.library/library/metadata/250741", spec.uri)
        assertEquals(mapOf("android.intent.extra.START_PLAYBACK" to true), spec.booleanExtras)
    }

    @Test
    fun `missing Plex app is reported as unavailable`() = runTest {
        val starter = RecordingStarter(StartOutcome.NotFound("not installed"))
        val result = PlexDeepLinkLauncher(starter).launch(PlayRequest(movie, false), server)
        assertEquals(LaunchResult.Unavailable(PlaybackStrategy.PLEX_DEEP_LINK, "not installed"), result)
    }

    @Test
    fun `internal player opens the player screen at the resume position`() = runTest {
        val opened = mutableListOf<PlayerRequest>()
        val result = InternalPlayerLauncher { opened += it; true }.launch(PlayRequest(movie, false), server)

        assertTrue(result is LaunchResult.Launched)
        assertEquals(listOf(PlayerRequest("250741", 320_000)), opened)
    }

    @Test
    fun `default chain starts with the internal player and never reaches the legacy intent`() {
        val chain = PlaybackStrategy.chainFor(PlaybackStrategy.DefaultOrder.first())
        assertEquals(
            listOf(PlaybackStrategy.INTERNAL_PLAYER, PlaybackStrategy.PLEX_DEEP_LINK, PlaybackStrategy.WATCH_LINK),
            chain,
        )
        assertFalse(PlaybackStrategy.PLEX_LEGACY_INTENT in chain)
    }

    @Test
    fun `chosen strategy goes first`() {
        assertEquals(
            listOf(PlaybackStrategy.WATCH_LINK, PlaybackStrategy.INTERNAL_PLAYER, PlaybackStrategy.PLEX_DEEP_LINK),
            PlaybackStrategy.chainFor(PlaybackStrategy.WATCH_LINK),
        )
        assertEquals(PlaybackStrategy.PLEX_LEGACY_INTENT, PlaybackStrategy.chainFor(PlaybackStrategy.PLEX_LEGACY_INTENT).first())
    }
}
