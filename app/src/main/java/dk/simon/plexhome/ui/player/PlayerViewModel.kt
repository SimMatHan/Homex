package dk.simon.plexhome.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.PmsApi
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.playback.internal.PlaybackInfo
import dk.simon.plexhome.playback.internal.StreamUrls
import dk.simon.plexhome.playback.internal.TimelineReporter
import dk.simon.plexhome.playback.internal.subtitleMimeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.UUID
import dk.simon.plexhome.domain.MediaItem as PlexItem

enum class StreamMode { DIRECT, HLS }

data class TrackOption(val label: String, val groupIndex: Int, val trackIndex: Int, val selected: Boolean)

data class PlayerUiState(
    val info: PlaybackInfo? = null,
    val mode: StreamMode = StreamMode.DIRECT,
    val loading: Boolean = true,
    val error: String? = null,
    val nextEpisode: PlexItem? = null,
    /** Seconds left before the next episode starts; null when the prompt is hidden. */
    val nextCountdown: Int? = null,
    val inIntro: Boolean = false,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesOff: Boolean = true,
    /** Set when the player should close (finished, or handed off to the Plex app). */
    val finished: Boolean = false,
)

/**
 * Owns the ExoPlayer instance. Plays the original file first (direct play); if the device cannot
 * decode it, falls back to the server's HLS transcode. Reports progress to Plex throughout.
 */
@OptIn(UnstableApi::class)
class PlayerViewModel(
    context: Context,
    private val initialRatingKey: String,
    private val initialStartMillis: Long,
    private val repository: LibraryRepository,
    private val api: PmsApi,
    okHttp: OkHttpClient,
    serverUri: String,
    /** Outlives this ViewModel, so the final "stopped" report is not cancelled with it. */
    private val appScope: CoroutineScope,
    /** Hands the current item to the official Plex app; returns true if it opened. */
    private val handOffToPlex: suspend (PlexItem) -> Boolean,
    /** Playback stopped at [positionMillis]; [watched] when scrobbled. Feeds Google TV's Watch Next. */
    private val onStopped: (item: PlexItem, positionMillis: Long, durationMillis: Long, watched: Boolean) -> Unit = { _, _, _, _ -> },
) : ViewModel() {

    private val urls = StreamUrls(serverUri)

    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(okHttp)))
        .setSeekBackIncrementMs(SEEK_STEP_MS)
        .setSeekForwardIncrementMs(SEEK_STEP_MS)
        .build()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var reporter: TimelineReporter? = null
    private var hlsSession: String? = null
    /** HLS streams start at the requested offset, so player time 0 = this position in the item. */
    private var hlsOffsetMillis = 0L
    private var progressJob: Job? = null
    private var countdownJob: Job? = null
    private var nextPromptDismissed = false

    init {
        // Safety net: there must never be two players. Stop any previous one first.
        activePlayer?.shutdown("replaced by a new player")
        activePlayer = this
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = onError(error)
            override fun onTracksChanged(tracks: Tracks) = publishTracks(tracks)
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) _state.update { it.copy(loading = false) }
                if (playbackState == Player.STATE_ENDED) onEnded()
            }
        })
        load(initialRatingKey, initialStartMillis)
    }

    /** Position in the movie/episode (not in the HLS stream). */
    fun position(): Long = hlsOffsetMillis + player.currentPosition

    fun duration(): Long = _state.value.info?.durationMillis?.takeIf { it > 0 } ?: player.duration.coerceAtLeast(0)

    private fun load(ratingKey: String, startMillis: Long) {
        progressJob?.cancel()
        countdownJob?.cancel()
        nextPromptDismissed = false
        _state.value = PlayerUiState()
        viewModelScope.launch {
            val info = try {
                repository.playbackInfo(ratingKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlexLog.w("Player: metadata for $ratingKey failed", e)
                null
            }
            if (info == null) {
                _state.update { it.copy(loading = false, error = "Kunne ikke hente titlen fra serveren.") }
                return@launch
            }
            PlexLog.i(
                "Player: ${info.item.title} ${info.item.episodeLabel.orEmpty()} start=${startMillis / 1000}s " +
                    "${info.container}/${info.videoCodec}/${info.audioCodec}",
            )
            reporter = TimelineReporter(api, ratingKey, info.durationMillis)
            _state.update { it.copy(info = info) }
            applyPlexTrackPreferences(info)
            playDirect(info, startMillis)
            startProgressLoop()
            if (info.item.type == MediaType.EPISODE) findNextEpisode(info.item)
        }
    }

    private fun playDirect(info: PlaybackInfo, startMillis: Long) {
        hlsOffsetMillis = 0
        val sidecars = info.subtitleStreams.mapNotNull { stream ->
            val key = stream.sidecarKey ?: return@mapNotNull null
            val mime = subtitleMimeType(stream.codec) ?: return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(urls.sidecar(key)))
                .setMimeType(mime)
                .setLanguage(stream.languageTag ?: stream.languageCode)
                .setLabel(stream.title)
                .setSelectionFlags(if (stream.selected) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }
        val item = MediaItem.Builder()
            .setUri(urls.direct(info.partKey))
            .setMediaId(info.item.ratingKey)
            .setSubtitleConfigurations(sidecars)
            .build()
        _state.update { it.copy(mode = StreamMode.DIRECT, loading = true, error = null) }
        player.setMediaItem(item, startMillis)
        player.prepare()
        player.playWhenReady = true
    }

    private fun playHls(info: PlaybackInfo, startMillis: Long) {
        stopTranscodeSession()
        val session = UUID.randomUUID().toString().also { hlsSession = it }
        hlsOffsetMillis = (startMillis / 1000) * 1000
        val item = MediaItem.Builder()
            .setUri(urls.hls(info.item.ratingKey, startMillis / 1000, session))
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setMediaId(info.item.ratingKey)
            .build()
        _state.update { it.copy(mode = StreamMode.HLS, loading = true, error = null) }
        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady = true
    }

    private fun onError(error: PlaybackException) {
        val info = _state.value.info ?: return
        PlexLog.w("Player error in ${_state.value.mode}: ${error.errorCodeName} ${error.message}", error)
        if (_state.value.mode == StreamMode.DIRECT) {
            PlexLog.i("Direct play failed, switching to HLS transcode")
            playHls(info, position())
        } else {
            _state.update {
                it.copy(loading = false, error = "Afspilningen fejlede (${error.errorCodeName}).")
            }
        }
    }

    // ---- Seeking (HLS restarts the transcode at the new position) ----

    fun seekBy(deltaMillis: Long) = seekTo(position() + deltaMillis)

    fun seekTo(targetMillis: Long) {
        val info = _state.value.info ?: return
        val target = targetMillis.coerceIn(0, (duration() - 1_000).coerceAtLeast(0))
        if (_state.value.mode == StreamMode.HLS) {
            playHls(info, target)
        } else {
            player.seekTo(target)
        }
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
        viewModelScope.launch { reporter?.onProgress(position(), player.isPlaying) }
    }

    fun skipIntro() {
        _state.value.info?.intro?.let { seekTo(it.endMillis) }
    }

    // ---- Plex sync, intro and next episode ----

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                val info = _state.value.info ?: continue
                if (player.playbackState == Player.STATE_IDLE) continue
                val pos = position()
                reporter?.onProgress(pos, player.isPlaying)
                _state.update { it.copy(inIntro = info.intro?.contains(pos) == true) }
                maybeOfferNextEpisode(info, pos)
            }
        }
    }

    private fun findNextEpisode(episode: PlexItem) {
        viewModelScope.launch {
            val next = runCatching { repository.episodeAfter(episode) }.getOrNull()
            PlexLog.i("Player: next episode = ${next?.episodeLabel ?: "none"}")
            _state.update { it.copy(nextEpisode = next) }
        }
    }

    private fun maybeOfferNextEpisode(info: PlaybackInfo, positionMillis: Long) {
        if (_state.value.nextEpisode == null || nextPromptDismissed || countdownJob != null) return
        val promptAt = info.creditsStartMillis ?: (info.durationMillis - CREDITS_FALLBACK_MS)
        if (positionMillis >= promptAt) startCountdown()
    }

    private fun startCountdown() {
        countdownJob = viewModelScope.launch {
            for (s in NEXT_COUNTDOWN_S downTo 1) {
                _state.update { it.copy(nextCountdown = s) }
                delay(1_000)
            }
            playNextEpisode()
        }
    }

    fun cancelNextEpisode() {
        countdownJob?.cancel()
        countdownJob = null
        nextPromptDismissed = true
        _state.update { it.copy(nextCountdown = null) }
    }

    fun playNextEpisode() {
        val next = _state.value.nextEpisode ?: return
        countdownJob?.cancel()
        countdownJob = null
        reportStopped()
        stopTranscodeSession()
        load(next.ratingKey, next.viewOffsetMillis ?: 0)
    }

    private fun onEnded() {
        if (_state.value.nextEpisode != null && !nextPromptDismissed) {
            playNextEpisode()
        } else {
            reportStopped()
            _state.update { it.copy(finished = true) }
        }
    }

    // ---- Audio and subtitle tracks ----

    /** Start with the audio language Plex has selected for this item, and its subtitle choice. */
    private fun applyPlexTrackPreferences(info: PlaybackInfo) {
        val audio = info.audioStreams.firstOrNull { it.selected }
        val subtitle = info.subtitleStreams.firstOrNull { it.selected }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setPreferredAudioLanguage(audio?.languageTag ?: audio?.languageCode)
            .setPreferredTextLanguage(subtitle?.languageTag ?: subtitle?.languageCode)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitle == null)
            .build()
    }

    private fun publishTracks(tracks: Tracks) {
        fun options(type: Int) = tracks.groups.withIndex()
            .filter { it.value.type == type }
            .flatMap { (groupIndex, group) ->
                (0 until group.length).filter { group.isTrackSupported(it) }.map { trackIndex ->
                    val format = group.getTrackFormat(trackIndex)
                    val language = format.language?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale("da")) }
                    val label = format.label ?: language?.replaceFirstChar { it.uppercase() } ?: "Spor ${groupIndex + 1}"
                    val channels = if (type == C.TRACK_TYPE_AUDIO && format.channelCount > 0) {
                        when (format.channelCount) { 1 -> " (mono)"; 2 -> " (stereo)"; 6 -> " (5.1)"; 8 -> " (7.1)"; else -> "" }
                    } else {
                        ""
                    }
                    TrackOption(label + channels, groupIndex, trackIndex, group.isTrackSelected(trackIndex))
                }
            }
        val textDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        _state.update {
            it.copy(
                audioTracks = options(C.TRACK_TYPE_AUDIO),
                subtitleTracks = options(C.TRACK_TYPE_TEXT),
                subtitlesOff = textDisabled || options(C.TRACK_TYPE_TEXT).none { o -> o.selected },
            )
        }
    }

    fun selectTrack(option: TrackOption) {
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(group.type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun subtitlesOff() {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        publishTracks(player.currentTracks)
    }

    // ---- Leaving the player ----

    /** Opens the current item in the official Plex app at the current position. */
    fun openInPlexApp() {
        val item = _state.value.info?.item ?: return
        val pos = position()
        player.pause()
        viewModelScope.launch {
            // Report first so the Plex app resumes exactly here.
            reporter?.onStopped(pos)
            if (handOffToPlex(item.copy(viewOffsetMillis = pos))) _state.update { it.copy(finished = true) }
        }
    }

    private fun reportStopped() {
        val reporter = reporter ?: return
        val info = _state.value.info ?: return
        val pos = position()
        appScope.launch {
            reporter.onStopped(pos)
            onStopped(info.item, pos, info.durationMillis, reporter.scrobbled)
        }
    }

    private fun stopTranscodeSession() {
        val session = hlsSession ?: return
        hlsSession = null
        appScope.launch { runCatching { api.stopTranscode(session) } }
    }

    /** App went to the background (Home button, screensaver, other app): pause and report. */
    fun onBackground() {
        if (released) return
        if (player.isPlaying) PlexLog.i("Player: app in background, pausing")
        player.pause()
        val reporter = reporter ?: return
        val pos = position()
        appScope.launch { reporter.onProgress(pos, playing = false) }
    }

    private var released = false

    private fun shutdown(why: String) {
        if (released) return
        released = true
        PlexLog.i("Player: releasing ($why)")
        progressJob?.cancel()
        countdownJob?.cancel()
        if (!_state.value.finished) reportStopped()
        stopTranscodeSession()
        player.release()
        if (activePlayer === this) activePlayer = null
    }

    override fun onCleared() = shutdown("left the player")

    companion object {
        /** The one player allowed to exist (process-wide). */
        @Volatile
        private var activePlayer: PlayerViewModel? = null

        const val SEEK_STEP_MS = 10_000L
        const val NEXT_COUNTDOWN_S = 10
        /** Without a credits marker, offer the next episode this long before the end. */
        const val CREDITS_FALLBACK_MS = 15_000L
    }
}
