package dk.simon.plexhome.ui.components

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class HeldSelectGuardTest {

    private val center = KeyEvent.KEYCODE_DPAD_CENTER

    @Test
    fun `the held OK from the long press is swallowed, a new press works`() {
        val guard = HeldSelectGuard()
        // The remote keeps repeating while held, then lets go: none of it may select anything.
        val held = listOf(true to 5, true to 6, true to 7, false to 0).map { (down, repeat) -> guard.swallow(center, down, repeat) }
        assertEquals(listOf(true, true, true, true), held)
        // A fresh press and release reach the menu.
        assertEquals(false, guard.swallow(center, down = true, repeatCount = 0))
        assertEquals(false, guard.swallow(center, down = false, repeatCount = 0))
    }

    @Test
    fun `arrow keys always pass, so the user can move while still holding OK`() {
        val guard = HeldSelectGuard()
        assertEquals(false, guard.swallow(KeyEvent.KEYCODE_DPAD_DOWN, down = true, repeatCount = 0))
        assertEquals(true, guard.swallow(center, down = false, repeatCount = 0))
    }

    @Test
    fun `opened by a short click, the first press already works`() {
        val guard = HeldSelectGuard()
        assertEquals(false, guard.swallow(KeyEvent.KEYCODE_ENTER, down = true, repeatCount = 0))
    }
}
