package dk.simon.plexhome.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/** Homex brand: near-black canvas, white focus (like the big streaming apps), violet→pink accent. */
object Homex {
    val Background = Color(0xFF09090D)
    val Surface = Color(0xFF14141B)
    val SurfaceRaised = Color(0xFF1E1E28)
    val Outline = Color(0xFF34343F)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA9A9B6)
    val TextTertiary = Color(0xFF8E8E9A) // ≥ 4.5:1 on Background
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFEC4899)
    val Focus = Color(0xFFFFFFFF)
    val Live = Color(0xFFE50914)
    /** "97 % match". */
    val Match = Color(0xFF3DDC97)

    val BrandGradient = Brush.linearGradient(listOf(Violet, Pink))
}

// Kept for older call sites.
val Background = Homex.Background
val Accent = Homex.Violet

private val colorScheme = darkColorScheme(
    primary = Homex.Violet,
    onPrimary = Color.White,
    secondary = Homex.Pink,
    background = Homex.Background,
    onBackground = Homex.TextPrimary,
    surface = Homex.Background,
    onSurface = Homex.TextPrimary,
    surfaceVariant = Homex.SurfaceRaised,
    onSurfaceVariant = Homex.TextSecondary,
    border = Homex.Outline,
)

/**
 * Slightly bolder headings than tv-material's defaults, and bigger small text for 3 m viewing:
 * descriptions (bodyLarge) 18 sp, nothing below 12 sp.
 */
private val typography = Typography().run {
    copy(
        bodyLarge = bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
        bodyMedium = bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
        bodySmall = bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
        titleSmall = titleSmall.copy(fontSize = 15.sp, lineHeight = 21.sp),
        labelMedium = labelMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelSmall = labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Row headings ("Fortsæt med at se"). */
val RowTitleStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Homex.TextPrimary)

@Composable
fun HomexTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
}
