package dk.simon.plexhome.playback.internal

import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * URLs for the internal player. No token in any URL: ExoPlayer uses the app's OkHttp client,
 * whose interceptor adds X-Plex-Token and X-Plex-Client-Identifier as headers.
 */
class StreamUrls(private val serverUri: String) {

    private val base = serverUri.trimEnd('/')

    /** Direct play: the original file, with HTTP range support (verified: 206 Partial Content). */
    fun direct(partKey: String): String = base + partKey

    /**
     * HLS transcode, verified with curl: returns a master playlist pointing at
     * `session/{session}/base/index.m3u8` with 5 s segments starting at [offsetSeconds].
     * `directStream=1` lets the server copy compatible streams instead of re-encoding.
     */
    fun hls(ratingKey: String, offsetSeconds: Long, session: String): String =
        "$base/video/:/transcode/universal/start.m3u8".toHttpUrl().newBuilder()
            .addQueryParameter("path", "/library/metadata/$ratingKey")
            .addQueryParameter("protocol", "hls")
            .addQueryParameter("directPlay", "0")
            .addQueryParameter("directStream", "1")
            .addQueryParameter("mediaIndex", "0")
            .addQueryParameter("partIndex", "0")
            .addQueryParameter("offset", offsetSeconds.toString())
            .addQueryParameter("fastSeek", "1")
            .addQueryParameter("session", session)
            .addQueryParameter("X-Plex-Session-Identifier", session)
            .build()
            .toString()

    fun sidecar(key: String): String = base + key
}

/** ExoPlayer MIME type for a Plex sidecar subtitle codec, or null if unsupported. */
fun subtitleMimeType(codec: String?): String? = when (codec?.lowercase()) {
    "srt", "subrip" -> "application/x-subrip"
    "ass", "ssa" -> "text/x-ssa"
    "vtt", "webvtt" -> "text/vtt"
    "ttml" -> "application/ttml+xml"
    else -> null
}
