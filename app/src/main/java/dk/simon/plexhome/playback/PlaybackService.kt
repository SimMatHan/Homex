package dk.simon.plexhome.playback

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.nextEpisode
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.CancellationException

data class PlaybackOutcome(
    /** The movie/episode that was actually handed off (shows resolve to an episode). */
    val played: MediaItem?,
    val attempts: List<LaunchResult>,
) {
    val launched: LaunchResult.Launched? get() = attempts.filterIsInstance<LaunchResult.Launched>().firstOrNull()
}

/**
 * Runs the [PlaybackLauncher] chain: resolves what to play, then tries each strategy
 * until one launches.
 */
class PlaybackService(
    private val launchers: Map<PlaybackStrategy, PlaybackLauncher>,
    private val repository: () -> LibraryRepository,
    private val server: () -> ServerConfig,
) {

    suspend fun play(
        item: MediaItem,
        fromStart: Boolean,
        chain: List<PlaybackStrategy>,
    ): PlaybackOutcome {
        val playable = try {
            resolvePlayable(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PlexLog.w("Could not resolve what to play for ${item.ratingKey}", e)
            null
        } ?: return PlaybackOutcome(null, emptyList())

        val request = PlayRequest(playable, fromStart)
        PlexLog.i(
            "Play ${playable.type} ${playable.ratingKey} \"${playable.title}\" ${playable.episodeLabel.orEmpty()} " +
                "offset=${request.offsetSeconds}s chain=$chain",
        )
        val attempts = mutableListOf<LaunchResult>()
        for (strategy in chain) {
            val launcher = launchers[strategy] ?: continue
            val result = try {
                launcher.launch(request, server())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LaunchResult.Unavailable(strategy, e.message ?: e.javaClass.simpleName)
            }
            PlexLog.i("Hand-off [$strategy] -> $result")
            attempts += result
            if (result is LaunchResult.Launched) break
        }
        return PlaybackOutcome(playable, attempts)
    }

    /**
     * Movies and episodes are re-fetched so the resume position is current (rows can be stale
     * after watching elsewhere). Shows play their next episode; seasons their first unwatched one.
     */
    internal suspend fun resolvePlayable(item: MediaItem): MediaItem? {
        val repo = repository()
        return when (item.type) {
            MediaType.MOVIE, MediaType.EPISODE -> repo.item(item.ratingKey) ?: item
            MediaType.SHOW -> {
                val show = if (item.onDeck != null) item else repo.item(item.ratingKey) ?: item
                show.onDeck?.let { return repo.item(it.ratingKey) ?: it }
                // No on-deck: first unwatched episode of the first unfinished season.
                val seasons = repo.seasons(show.ratingKey)
                val season = seasons.firstOrNull { it.number > 0 && it.watchedCount < it.episodeCount }
                    ?: seasons.firstOrNull()
                    ?: return null
                val episodes = repo.episodes(season.ratingKey)
                nextEpisode(show, episodes) ?: episodes.firstOrNull()
            }
            MediaType.SEASON -> {
                val episodes = repo.episodes(item.ratingKey)
                episodes.firstOrNull { it.viewCount == 0 || it.progress != null } ?: episodes.firstOrNull()
            }
            MediaType.OTHER -> null
        }
    }
}
