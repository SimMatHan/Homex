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
    val armed = remember { booleanArrayOf(false) }
    return onPreviewKeyEvent { event ->
        val native = event.nativeKeyEvent
        val select = native.keyCode == NativeKeyEvent.KEYCODE_DPAD_CENTER ||
            native.keyCode == NativeKeyEvent.KEYCODE_ENTER ||
            native.keyCode == NativeKeyEvent.KEYCODE_NUMPAD_ENTER
        when {
            !select || armed[0] -> false
            event.type == KeyEventType.KeyDown && native.repeatCount == 0 -> {
                armed[0] = true
                false
            }
            else -> true // still the held press from the long click: swallow it
        }
    }
}
