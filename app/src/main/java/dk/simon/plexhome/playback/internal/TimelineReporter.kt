package dk.simon.plexhome.playback.internal

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.PmsApi
import kotlinx.coroutines.CancellationException

/**
 * Keeps Plex in sync while the internal player runs:
 * - `/:/timeline` with state=playing every [intervalMillis] and immediately on pause/stop,
 * - `/:/scrobble` once when more than [watchedThreshold] of the item has been watched.
 * Both endpoints verified with curl (fixtures/pms_timeline_response.json).
 */
class TimelineReporter(
    private val api: PmsApi,
    private val ratingKey: String,
    private val durationMillis: Long,
    private val clock: () -> Long = System::currentTimeMillis,
    private val intervalMillis: Long = 10_000,
    private val watchedThreshold: Double = 0.9,
) {
    private var lastSentAt: Long? = null
    private var lastState: String? = null

    var scrobbled: Boolean = false
        private set

    /** Call regularly (e.g. every second) with the current position. */
    suspend fun onProgress(positionMillis: Long, playing: Boolean) {
        val state = if (playing) PLAYING else PAUSED
        val now = clock()
        val due = lastSentAt?.let { now - it >= intervalMillis } ?: true
        if (state != lastState || due) send(state, positionMillis)
        maybeScrobble(positionMillis)
    }

    suspend fun onStopped(positionMillis: Long) {
        send(STOPPED, positionMillis)
        maybeScrobble(positionMillis)
    }

    private suspend fun maybeScrobble(positionMillis: Long) {
        if (scrobbled || durationMillis <= 0) return
        if (positionMillis.toDouble() / durationMillis > watchedThreshold) {
            safely("scrobble") { api.scrobble(ratingKey) }
            scrobbled = true
            PlexLog.i("Scrobbled $ratingKey (marked as watched)")
        }
    }

    private suspend fun send(state: String, positionMillis: Long) {
        lastSentAt = clock()
        lastState = state
        safely("timeline $state @${positionMillis / 1000}s") {
            api.timeline(
                ratingKey = ratingKey,
                key = "/library/metadata/$ratingKey",
                state = state,
                timeMillis = positionMillis.coerceIn(0, durationMillis.coerceAtLeast(0)),
                durationMillis = durationMillis,
            )
        }
    }

    /** Sync must never break playback; failures are logged and retried on the next tick. */
    private suspend fun safely(what: String, block: suspend () -> Any) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PlexLog.w("Timeline sync failed ($what): ${e.message}")
        }
    }

    companion object {
        const val PLAYING = "playing"
        const val PAUSED = "paused"
        const val STOPPED = "stopped"
    }
}
