package dk.simon.plexhome.playback.internal

import dk.simon.plexhome.data.model.MetadataDto
import dk.simon.plexhome.data.model.StreamDto
import dk.simon.plexhome.data.pms.toMediaItem
import dk.simon.plexhome.domain.MediaItem

enum class StreamKind { AUDIO, SUBTITLE }

/** A Plex audio or subtitle stream (from `Media[0].Part[0].Stream`). */
data class StreamInfo(
    val id: Long,
    val kind: StreamKind,
    val title: String,
    /** ISO 639-2 (e.g. "dan", "eng"). */
    val languageCode: String?,
    /** BCP 47 (e.g. "da", "en"); what ExoPlayer reports for tracks. */
    val languageTag: String?,
    val codec: String?,
    val selected: Boolean,
    val forced: Boolean,
    /** Server path for external (sidecar) subtitle files, e.g. /library/streams/123. */
    val sidecarKey: String?,
)

data class TimeRange(val startMillis: Long, val endMillis: Long) {
    operator fun contains(positionMillis: Long) = positionMillis in startMillis until endMillis
}

/** Everything the internal player needs for one movie or episode. */
data class PlaybackInfo(
    val item: MediaItem,
    /** e.g. /library/parts/385450/1795794815/file.mp4 */
    val partKey: String,
    val durationMillis: Long,
    val container: String?,
    val videoCodec: String?,
    val audioCodec: String?,
    val audioStreams: List<StreamInfo>,
    val subtitleStreams: List<StreamInfo>,
    val intro: TimeRange?,
    /** Start of the final credits; where "next episode" is offered. */
    val creditsStartMillis: Long?,
)

internal fun MetadataDto.toPlaybackInfo(): PlaybackInfo? {
    val media = media.firstOrNull() ?: return null
    val part = media.parts.firstOrNull() ?: return null
    val partKey = part.key ?: return null
    val streams = part.streams
    return PlaybackInfo(
        item = toMediaItem(),
        partKey = partKey,
        durationMillis = duration ?: part.duration ?: media.duration ?: 0,
        container = part.container ?: media.container,
        videoCodec = streams.firstOrNull { it.streamType == 1 }?.codec,
        audioCodec = streams.firstOrNull { it.streamType == 2 }?.codec,
        audioStreams = streams.filter { it.streamType == 2 }.map { it.toStreamInfo(StreamKind.AUDIO) },
        subtitleStreams = streams.filter { it.streamType == 3 }.map { it.toStreamInfo(StreamKind.SUBTITLE) },
        intro = markers.firstOrNull { it.type == "intro" }?.let { TimeRange(it.startTimeOffset, it.endTimeOffset) },
        creditsStartMillis = (markers.firstOrNull { it.type == "credits" && it.final == true }
            ?: markers.lastOrNull { it.type == "credits" })?.startTimeOffset,
    )
}

private fun StreamDto.toStreamInfo(kind: StreamKind) = StreamInfo(
    id = id,
    kind = kind,
    title = extendedDisplayTitle ?: displayTitle ?: title ?: languageCode ?: "Spor $id",
    languageCode = languageCode,
    languageTag = languageTag,
    codec = codec,
    selected = selected == true,
    forced = forced == true,
    sidecarKey = key,
)
