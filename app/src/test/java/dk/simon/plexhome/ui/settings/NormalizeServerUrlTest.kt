package dk.simon.plexhome.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NormalizeServerUrlTest {

    @Test
    fun `adds http scheme and strips trailing slash`() {
        assertEquals("http://192.168.1.10:32400", normalizeServerUrl(" 192.168.1.10:32400/ "))
    }

    @Test
    fun `keeps https plex direct urls`() {
        val url = "https://1-2-3-4.abc123.plex.direct:32400"
        assertEquals(url, normalizeServerUrl(url))
    }

    @Test
    fun `rejects garbage`() {
        assertNull(normalizeServerUrl(""))
        assertNull(normalizeServerUrl("ftp://host"))
        assertNull(normalizeServerUrl("my server"))
        assertNull(normalizeServerUrl("http://"))
    }
}
