package dk.simon.plexhome.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/** Fallback when PIN login or discovery fails: enter server URL and token by hand. */
@Composable
fun ManualSetupScreen(
    viewModel: ManualSetupViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Box(Modifier.fillMaxSize().padding(64.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.width(900.dp)) {
                Text("Manuel opsætning", style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Server-URL fx https://1-2-3-4.abc123.plex.direct:32400 eller http://192.168.1.10:32400",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
                TvTextField(
                    label = "Server-URL",
                    state = viewModel.url,
                    keyboardType = KeyboardType.Uri,
                )
                Spacer(Modifier.height(16.dp))
                TvTextField(
                    label = "Plex-token",
                    state = viewModel.token,
                    keyboardType = KeyboardType.Password,
                    secret = true,
                )
                Spacer(Modifier.height(24.dp))
                state.message?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Button(onClick = viewModel::save, enabled = !state.busy) {
                        Text(if (state.busy) "Tester forbindelse …" else "Test og gem")
                    }
                    OutlinedButton(onClick = onBack) { Text("Tilbage") }
                }
            }
        }
    }
}

@Composable
private fun TvTextField(
    label: String,
    state: TextFieldState,
    keyboardType: KeyboardType,
    secret: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val modifier = Modifier
        .fillMaxWidth()
        .background(colors.surfaceVariant, shape)
        .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) colors.primary else colors.border), shape)
        .padding(horizontal = 20.dp, vertical = 16.dp)
    val textStyle = MaterialTheme.typography.titleLarge.copy(color = colors.onSurface)
    val keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next)

    Column {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        if (secret) {
            BasicSecureTextField(
                state = state,
                modifier = modifier,
                textStyle = textStyle,
                keyboardOptions = keyboardOptions,
                interactionSource = interaction,
                cursorBrush = SolidColor(colors.primary),
            )
        } else {
            BasicTextField(
                state = state,
                modifier = modifier,
                textStyle = textStyle,
                keyboardOptions = keyboardOptions,
                lineLimits = TextFieldLineLimits.SingleLine,
                interactionSource = interaction,
                cursorBrush = SolidColor(colors.primary),
            )
        }
    }
}
