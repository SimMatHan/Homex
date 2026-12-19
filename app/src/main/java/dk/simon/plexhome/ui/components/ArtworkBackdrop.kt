package dk.simon.plexhome.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.tv.material3.MaterialTheme
import coil3.compose.AsyncImage

/**
 * Backdrop artwork in the top-right corner, faded into the background on the left and bottom.
 *
 * Performance: the Chromecast GPU struggles with full-screen overdraw. An image plus two
 * full-screen gradients redrawn every frame (while cards animate) made ~75 % of frames janky.
 * Here the artwork covers only part of the screen, the fades are drawn on that area only, and
 * everything is rendered into its own offscreen layer that is cheap to composite each frame.
 * Measured on the Chromecast with tools/jank.sh: 74 % → 12 % janky frames.
 */
@Composable
fun BoxScope.ArtworkBackdrop(
    url: String?,
    widthFraction: Float = 0.7f,
    heightFraction: Float = 0.7f,
) {
    val bg = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .fillMaxWidth(widthFraction)
            .fillMaxHeight(heightFraction)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val fadeLeft = Brush.horizontalGradient(0f to bg, 0.35f to bg.copy(alpha = 0.6f), 0.7f to Color.Transparent)
                val fadeBottom = Brush.verticalGradient(0.45f to Color.Transparent, 1f to bg)
                onDrawWithContent {
                    drawContent()
                    drawRect(fadeLeft)
                    drawRect(fadeBottom)
                }
            },
    ) {
        Crossfade(targetState = url, animationSpec = tween(250), label = "backdrop") { target ->
            if (target != null) {
                AsyncImage(
                    model = target,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
