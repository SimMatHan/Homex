package dk.simon.plexhome.playback

import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaItem

/** Ways to start playback. Order of declaration is the default fallback order. */
enum class PlaybackStrategy(val label: String, val description: String) {
    INTERNAL_PLAYER(
        "Indbygget afspiller",
        "Afspiller i Plex Home – du bliver i appen, og seerstatus synkroniseres med Plex.",
    ),
    PLEX_DEEP_LINK(
        "Plex-app (deep link)",
        "plex://watch/video?uri=server://… – starter afspilning direkte fra rigtig position.",
    ),
    WATCH_LINK(
        "Plex-app (watch-link)",
        "https://watch.plex.tv/… – åbner titlens side i Plex, uden at starte afspilning.",
    ),
    PLEX_LEGACY_INTENT(
        "Plex-app (gammelt intent)",
        "plex://server://… + START_PLAYBACK – virker ikke med Plex-app 2026.x (åbner kun forsiden).",
    ),
    ;

    companion object {
        /**
         * Internal player first (stay in the app, chosen by the user after phase 3); the Plex app
         * deep link is the fallback – it was the only Plex strategy that starts the right title at
         * the right position in the hand-off test (Plex app 2026.24.1).
         */
        val DefaultOrder = listOf(INTERNAL_PLAYER, PLEX_DEEP_LINK, WATCH_LINK)

        /**
         * The legacy intent "succeeds" (no exception) while Plex ignores it, so it would stop the
         * fallback chain. It is therefore only used when explicitly chosen.
         */
        fun chainFor(preferred: PlaybackStrategy): List<PlaybackStrategy> =
            listOf(preferred) + DefaultOrder.filterNot { it == preferred }
    }
}

/** A movie or episode to play. Shows and seasons are resolved to an episode first. */
data class PlayRequest(
    val item: MediaItem,
    val fromStart: Boolean,
) {
    /** Resume position in whole seconds, or 0 when starting over / never started. */
    val offsetSeconds: Long
        get() = if (fromStart) 0 else (item.viewOffsetMillis ?: 0) / 1000
}

sealed interface LaunchResult {
    val strategy: PlaybackStrategy

    /** The other app (or our player) was started. It may still ignore the request, see hand-off test. */
    data class Launched(override val strategy: PlaybackStrategy, val detail: String) : LaunchResult

    /** This strategy cannot be used for this request; the chain moves on. */
    data class Unavailable(override val strategy: PlaybackStrategy, val reason: String) : LaunchResult
}

interface PlaybackLauncher {
    val strategy: PlaybackStrategy
    suspend fun launch(request: PlayRequest, server: ServerConfig): LaunchResult
}

/** Platform-free description of an Intent, so intent building can be unit tested. */
data class IntentSpec(
    val action: String,
    val uri: String,
    val packageName: String?,
    val categories: Set<String> = emptySet(),
    val booleanExtras: Map<String, Boolean> = emptyMap(),
) {
    fun describe(): String = buildString {
        append("action=").append(action)
        append(" data=").append(uri)
        packageName?.let { append(" package=").append(it) }
        if (categories.isNotEmpty()) append(" categories=").append(categories.joinToString(","))
        booleanExtras.forEach { (k, v) -> append(" extra ").append(k).append('=').append(v) }
    }
}

sealed interface StartOutcome {
    data object Started : StartOutcome
    data class NotFound(val reason: String) : StartOutcome
}

/** Starts an [IntentSpec] on the device. Android implementation in [AndroidIntentStarter]. */
fun interface IntentStarter {
    fun start(spec: IntentSpec): StartOutcome
}

const val PLEX_PACKAGE = "com.plexapp.android"
const val ACTION_VIEW = "android.intent.action.VIEW"
const val CATEGORY_BROWSABLE = "android.intent.category.BROWSABLE"
const val EXTRA_START_PLAYBACK = "android.intent.extra.START_PLAYBACK"
