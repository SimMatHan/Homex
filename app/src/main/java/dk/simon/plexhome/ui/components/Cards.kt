package dk.simon.plexhome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.ui.theme.Homex

val PosterWidth = 112.dp
val LandscapeWidth = 236.dp
private val CardShape = RoundedCornerShape(8.dp)

/** requestFocus() throws if the node is not laid out yet; on TV that is never worth a crash. */
fun FocusRequester.tryRequestFocus(): Boolean =
    try {
        requestFocus()
        true
    } catch (_: IllegalStateException) {
        false
    }

/**
 * Requests focus when a pointer (mouse / LG Magic Remote style pointer) hovers the element,
 * so hover and D-pad focus behave the same.
 */
@Composable
fun Modifier.focusOnHover(): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val requester = remember { FocusRequester() }
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(hovered) { if (hovered) requester.tryRequestFocus() }
    return this.focusRequester(requester).hoverable(interaction)
}

/** Artwork card: white outline and a slight zoom on focus (no glow – too heavy for the Chromecast). */
@Composable
private fun MediaCard(
    width: Dp,
    aspectRatio: Float,
    imageUrl: String?,
    placeholderTitle: String,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {},
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .width(width)
            .aspectRatio(aspectRatio)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .focusOnHover(),
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.1f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Homex.Focus), shape = CardShape),
        ),
        colors = CardDefaults.colors(containerColor = Homex.SurfaceRaised),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Title behind the image: visible while loading or if there is no artwork.
            Text(
                placeholderTitle,
                style = MaterialTheme.typography.labelLarge,
                color = Homex.TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(8.dp),
            )
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = placeholderTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            overlay()
        }
    }
}

@Composable
fun PosterCard(
    item: MediaItem,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    badgeHighlight: Boolean = false,
) {
    MediaCard(
        width = PosterWidth,
        aspectRatio = 2f / 3f,
        imageUrl = imageUrl,
        placeholderTitle = item.title,
        onClick = onClick,
        onFocused = onFocused,
        modifier = modifier,
        overlay = {
            Box(Modifier.fillMaxSize()) {
                badge?.let { HxBadge(it, Modifier.align(Alignment.TopStart).padding(6.dp), highlight = badgeHighlight) }
                if (item.isWatched) HxBadge("✓ SET", Modifier.align(Alignment.TopEnd).padding(6.dp))
                item.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
            }
        },
    )
}

/** Poster with a source badge and a short reason ("Nr. 3 på Netflix · minder om …"). */
@Composable
fun RecommendationCard(
    item: MediaItem,
    reason: String,
    badge: String?,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(Modifier.width(PosterWidth)) {
        PosterCard(
            item, imageUrl, onClick, onFocused, modifier,
            badge = badge, badgeHighlight = badge?.startsWith("TOP") == true,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            reason,
            style = MaterialTheme.typography.labelMedium,
            color = Homex.TextTertiary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Netflix-style Top 10 card: a huge outlined rank number tucked behind the poster. */
@Composable
fun Top10Card(
    rank: Int,
    item: MediaItem,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Filled, dark-grey numbers: an outlined (stroked) 150 sp glyph had to be re-rendered every
    // frame while the row scrolled and roughly doubled the jank on the Chromecast.
    val number = TextStyle(
        fontSize = 150.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-8).sp,
        color = Homex.SurfaceRaised,
    )
    Row(verticalAlignment = Alignment.Bottom) {
        Text(rank.toString(), style = number, modifier = Modifier.offset(y = 22.dp))
        Box(Modifier.offset(x = (-18).dp)) {
            PosterCard(item, imageUrl, onClick, onFocused, modifier)
        }
    }
}

/** 16:9 card for "Fortsæt med at se": progress and episode inside the artwork, title below. */
@Composable
fun LandscapeCard(
    item: MediaItem,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(Modifier.width(LandscapeWidth)) {
        MediaCard(
            width = LandscapeWidth,
            aspectRatio = 16f / 9f,
            imageUrl = imageUrl,
            placeholderTitle = item.title,
            onClick = onClick,
            onFocused = onFocused,
            modifier = modifier,
            overlay = {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(56.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))),
                    )
                    item.episodeLabel?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 12.dp),
                        )
                    }
                    item.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        Text(item.title, style = MaterialTheme.typography.titleSmall, color = Homex.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val sub = item.episodeTitle?.takeIf { item.episodeLabel != null } ?: formatRemaining(item) ?: item.year?.toString()
        if (sub != null) {
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Homex.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .background(Color.White.copy(alpha = 0.25f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress)
                .height(4.dp)
                .background(Homex.BrandGradient),
        )
    }
}

/** Grey placeholder shown while a row loads. */
@Composable
fun SkeletonCard(landscape: Boolean) {
    Box(
        Modifier
            .width(if (landscape) LandscapeWidth else PosterWidth)
            .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
            .clip(CardShape)
            .background(Homex.Surface),
    )
}
