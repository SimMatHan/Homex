package dk.simon.plexhome.playback.internal

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerResponse
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackInfoTest {

    private fun info(fixture: String) =
        Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read(fixture))
            .mediaContainer.metadata.single().toPlaybackInfo()!!

    @Test
    fun `movie exposes part key, codecs and an embedded danish subtitle`() {
        val info = info("pms_metadata_movie_streams.json")

        assertTrue(info.partKey.startsWith("/library/parts/"))
        assertEquals("mp4", info.container)
        assertEquals("h264", info.videoCodec)
        assertEquals("aac", info.audioCodec)
        val sub = info.subtitleStreams.single()
        assertEquals("mov_text", sub.codec)
        assertEquals("dan", sub.languageCode)
        assertNull("embedded, not sidecar", sub.sidecarKey)
        assertFalse(sub.selected)
    }

    @Test
    fun `episode keeps the audio track Plex has selected`() {
        val info = info("pms_metadata_episode_streams.json")
        val audio = info.audioStreams.single()
        assertTrue(audio.selected)
        assertEquals("en", audio.languageTag)
        assertEquals(1_693_995L, info.durationMillis)
    }

    @Test
    fun `markers give the intro range and the final credits start`() {
        val info = info("pms_metadata_episode_markers.json")

        assertEquals(TimeRange(990, 58_028), info.intro)
        assertTrue(30_000L in info.intro!!)
        assertFalse(58_028L in info.intro!!)
        assertEquals(1_612_595L, info.creditsStartMillis)
    }

    @Test
    fun `items without markers have no intro or credits`() {
        val info = info("pms_metadata_movie_streams.json")
        assertNull(info.intro)
        assertNull(info.creditsStartMillis)
    }

    @Test
    fun `direct play url is the part on the server, without token`() {
        val urls = StreamUrls("https://203-0-113-10.abc.plex.direct:46637/")
        assertEquals(
            "https://203-0-113-10.abc.plex.direct:46637/library/parts/385450/1795794815/file.mp4",
            urls.direct("/library/parts/385450/1795794815/file.mp4"),
        )
    }

    @Test
    fun `hls url carries the verified transcode parameters`() {
        val url = StreamUrls("https://server:46637").hls("42255", offsetSeconds = 60, session = "abc").toHttpUrl()

        assertEquals("/video/:/transcode/universal/start.m3u8", url.encodedPath)
        assertEquals("/library/metadata/42255", url.queryParameter("path"))
        assertEquals("hls", url.queryParameter("protocol"))
        assertEquals("0", url.queryParameter("directPlay"))
        assertEquals("1", url.queryParameter("directStream"))
        assertEquals("60", url.queryParameter("offset"))
        assertEquals("abc", url.queryParameter("session"))
        assertNull(url.queryParameter("X-Plex-Token"))
    }

    @Test
    fun `sidecar subtitle mime types`() {
        assertEquals("application/x-subrip", subtitleMimeType("srt"))
        assertEquals("text/x-ssa", subtitleMimeType("ASS"))
        assertEquals("text/vtt", subtitleMimeType("vtt"))
        assertNull(subtitleMimeType("pgs"))
    }
}
