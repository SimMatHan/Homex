package dk.simon.plexhome

import org.junit.Assert.assertEquals
import org.junit.Test

class LogTagTest {
    @Test
    fun `log tag matches the documented logcat filter`() {
        // README and troubleshooting docs tell the user to run `adb logcat -s PlexHome`.
        assertEquals("PlexHome", LOG_TAG)
    }
}
