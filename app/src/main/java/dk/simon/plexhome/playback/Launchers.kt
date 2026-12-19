package dk.simon.plexhome.playback

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaType
import java.net.URLEncoder

/** `server://{machineIdentifier}/com.plexapp.plugins.library/library/metadata/{ratingKey}` */
internal fun serverItemUri(machineIdentifier: String, ratingKey: String): String =
    "server://$machineIdentifier/com.plexapp.plugins.library/library/metadata/$ratingKey"

private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

private fun IntentStarter.startAndReport(strategy: PlaybackStrategy, spec: IntentSpec): LaunchResult {
    PlexLog.i("Hand-off [$strategy] ${spec.describe()}")
    return when (val outcome = start(spec)) {
        StartOutcome.Started -> LaunchResult.Launched(strategy, spec.describe())
        is StartOutcome.NotFound -> LaunchResult.Unavailable(strategy, outcome.reason)
    }
}

/**
 * Primary strategy. The Plex app (2026.x, React Native) routes `plex://watch/video?uri=…&offset=…`
 * straight into its player. Found in the app's own link handling and verified on the Chromecast:
 * correct title, and `offset` (seconds) is honoured.
 */
class PlexDeepLinkLauncher(private val starter: IntentStarter) : PlaybackLauncher {
    override val strategy = PlaybackStrategy.PLEX_DEEP_LINK

    override suspend fun launch(request: PlayRequest, server: ServerConfig): LaunchResult =
        starter.startAndReport(strategy, spec(request, server.machineIdentifier))

    companion object {
        fun spec(request: PlayRequest, machineIdentifier: String) = IntentSpec(
            action = ACTION_VIEW,
            uri = "plex://watch/video?uri=" + encode(serverItemUri(machineIdentifier, request.item.ratingKey)) +
                "&offset=" + request.offsetSeconds,
            packageName = PLEX_PACKAGE,
        )
    }
}

/**
 * The intent from the original brief. Kept for older Plex app versions; on 2026.24.1 it only
 * brings the Plex home screen to the front (verified), so it is not part of the default chain.
 */
class PlexLegacyIntentLauncher(
    private val starter: IntentStarter,
    private val startPlayback: Boolean = true,
) : PlaybackLauncher {
    override val strategy = PlaybackStrategy.PLEX_LEGACY_INTENT

    override suspend fun launch(request: PlayRequest, server: ServerConfig): LaunchResult =
        starter.startAndReport(strategy, spec(request, server.machineIdentifier, startPlayback))

    companion object {
        fun spec(request: PlayRequest, machineIdentifier: String, startPlayback: Boolean) = IntentSpec(
            action = ACTION_VIEW,
            uri = "plex://" + serverItemUri(machineIdentifier, request.item.ratingKey),
            packageName = PLEX_PACKAGE,
            booleanExtras = mapOf(EXTRA_START_PLAYBACK to startPlayback),
        )
    }
}

/** Opens the title's public page (https://watch.plex.tv/…) in the Plex app. Does not start playback. */
class WatchPlexLinkLauncher(
    private val starter: IntentStarter,
    private val links: WatchLinkResolver,
    /** Episodes only carry their show's plex:// guid, so the show's IMDb/TMDB ids are looked up. */
    private val showGuids: suspend (showRatingKey: String) -> List<String>,
) : PlaybackLauncher {
    override val strategy = PlaybackStrategy.WATCH_LINK

    override suspend fun launch(request: PlayRequest, server: ServerConfig): LaunchResult {
        val item = request.item
        // Public pages exist per movie/show, so episodes link to their show.
        val type = if (item.type == MediaType.MOVIE) MediaType.MOVIE else MediaType.SHOW
        val guids = when {
            type == MediaType.MOVIE || item.type == MediaType.SHOW -> item.guids
            else -> item.showRatingKey?.let { runCatching { showGuids(it) }.getOrNull() }.orEmpty()
        }
        val url = links.publicPageUrl(guids, type)
            ?: return LaunchResult.Unavailable(strategy, "Fandt ingen watch.plex.tv-side (mangler IMDb/TMDB-id)")
        return starter.startAndReport(
            strategy,
            IntentSpec(ACTION_VIEW, url, PLEX_PACKAGE, categories = setOf(CATEGORY_BROWSABLE)),
        )
    }
}

/** A request to open the internal player screen (collected by the navigation). */
data class PlayerRequest(val ratingKey: String, val startMillis: Long)

/** Opens Plex Home's own Media3 player (ui/player). */
class InternalPlayerLauncher(
    private val openPlayer: (PlayerRequest) -> Boolean,
) : PlaybackLauncher {
    override val strategy = PlaybackStrategy.INTERNAL_PLAYER

    override suspend fun launch(request: PlayRequest, server: ServerConfig): LaunchResult {
        val playerRequest = PlayerRequest(request.item.ratingKey, request.offsetSeconds * 1000)
        PlexLog.i("Hand-off [$strategy] $playerRequest")
        return if (openPlayer(playerRequest)) {
            LaunchResult.Launched(strategy, "intern afspiller ratingKey=${playerRequest.ratingKey} start=${request.offsetSeconds}s")
        } else {
            LaunchResult.Unavailable(strategy, "Afspilleren kunne ikke åbnes")
        }
    }
}
