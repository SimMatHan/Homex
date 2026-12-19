package dk.simon.plexhome.data.pms

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ImageUrlsTest {

    private val urls = ImageUrls("https://203-0-113-10.abc.plex.direct:46637/")

    @Test
    fun `poster goes through the photo transcoder with the requested size`() {
        val url = urls.poster("/library/metadata/250741/thumb/1796076168")!!.toHttpUrl()

        assertEquals("/photo/:/transcode", url.encodedPath)
        assertEquals("232", url.queryParameter("width"))
        assertEquals("348", url.queryParameter("height"))
        assertEquals("1", url.queryParameter("minSize"))
        assertEquals("1", url.queryParameter("upscale"))
        assertEquals("/library/metadata/250741/thumb/1796076168", url.queryParameter("url"))
        assertEquals(46637, url.port)
    }

    @Test
    fun `token is never part of the url`() {
        assertFalse("X-Plex-Token" in urls.backdrop("/library/metadata/1/art/2")!!)
    }

    @Test
    fun `missing artwork gives no url`() {
        assertNull(urls.poster(null))
        assertNull(urls.landscape(""))
    }
}
