package dk.simon.plexhome.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val Background = Color(0xFF101216)
val Accent = Color(0xFFE5A00D)

private val colorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF1A1300),
    background = Background,
    surface = Background,
    onSurface = Color(0xFFECECEC),
    onSurfaceVariant = Color(0xFFB8B8B8),
)

@Composable
fun PlexHomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorScheme, content = content)
}
