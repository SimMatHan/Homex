package dk.simon.plexhome.ui

import android.content.Context
import android.widget.Toast
import dk.simon.plexhome.AppContainer
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.playback.LaunchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the ▶ buttons call: runs the playback chain from settings and reports failures. */
class PlaybackController(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val context: Context,
) {
    fun play(item: MediaItem, fromStart: Boolean) {
        scope.launch {
            val outcome = container.playbackService.play(item, fromStart, container.settingsStore.playbackChain())
            val message = when {
                outcome.played == null -> "Kunne ikke finde noget at afspille."
                outcome.launched != null -> null
                else -> outcome.attempts.filterIsInstance<LaunchResult.Unavailable>().lastOrNull()?.reason
                    ?: "Ingen afspilningsmetode virkede."
            }
            message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        }
    }
}
