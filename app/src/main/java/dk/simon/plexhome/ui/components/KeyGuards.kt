package dk.simon.plexhome.ui.components

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * For panels opened by a long press on OK: while the remote's OK button is still held, Android
 * keeps sending repeated "OK down" events and finally "OK up" – which would select the panel's
 * first button the moment the user lets go. This swallows OK until a fresh press (a key-down
 * with repeat count 0) arrives.
 */
@Composable
fun Modifier.ignoreHeldSelectKey(): Modifier {
    val guard = remember { HeldSelectGuard() }
    return onPreviewKeyEvent { event ->
        val native = event.nativeKeyEvent
        guard.swallow(native.keyCode, event.type == KeyEventType.KeyDown, native.repeatCount)
    }
}

/** The logic behind [ignoreHeldSelectKey], separate so it can be unit tested. */
class HeldSelectGuard {
    private var armed = false

    /** True = swallow this key event. */
    fun swallow(keyCode: Int, down: Boolean, repeatCount: Int): Boolean {
        val select = keyCode == NativeKeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == NativeKeyEvent.KEYCODE_ENTER ||
            keyCode == NativeKeyEvent.KEYCODE_NUMPAD_ENTER
        if (!select || armed) return false
        if (down && repeatCount == 0) {
            armed = true // a fresh press: from now on OK works normally
            return false
        }
        return true // still the held press from the long click
    }
}
