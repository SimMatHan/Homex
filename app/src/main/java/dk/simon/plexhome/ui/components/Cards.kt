package dk.simon.plexhome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusRequesterModifierNode
import androidx.compose.ui.focus.requestFocus
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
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
 *
 * A plain Modifier.Node: no remembered state and no coroutines per card. The previous
 * hoverable()+LaunchedEffect version started two coroutines for every card that was composed,
 * which showed up when whole rows were composed during fast D-pad scrolling.
 */
fun Modifier.focusOnHover(): Modifier = this then FocusOnHoverElement

private object FocusOnHoverElement : ModifierNodeElement<FocusOnHoverNode>() {
    override fun create() = FocusOnHoverNode()
    override fun update(node: FocusOnHoverNode) = Unit
    override fun hashCode() = 0
    override fun equals(other: Any?) = other === this
}

private class FocusOnHoverNode : Modifier.Node(), PointerInputModifierNode, FocusRequesterModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass == PointerEventPass.Main && pointerEvent.type == PointerEventType.Enter) {
            try {
                requestFocus()
            } catch (_: IllegalStateException) {
                // Not attached/laid out yet.
            }
        }
    }

    override fun onCancelPointerInput() = Unit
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
    onLongClick: (() -> Unit)? = null,
    overlay: @Composable () -> Unit = {},
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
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
            // The title is only laid out when there is no artwork (text layout per card is
            // expensive on the Chromecast when a whole row is composed at once).
            var failed by remember(imageUrl) { mutableStateOf(imageUrl == null) }
            if (failed) {
                Text(
                    placeholderTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = Homex.TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                )
            }
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = placeholderTitle,
                    contentScale = ContentScale.Crop,
                    onError = { failed = true },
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
    /** Show the IMDb/TMDB score on the artwork (recommendation rows). */
    showRating: Boolean = false,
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
                if (showRating) item.externalRating?.let { RatingChip(it, Modifier.align(Alignment.BottomStart).padding(6.dp)) }
                item.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
            }
        },
    )
}

/** Poster with a badge and, below it, "92 % match" and a short reason ("Nr. 3 lige nu", "Også med …"). */
@Composable
fun RecommendationCard(
    item: MediaItem,
    reason: String,
    badge: String?,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    match: Int? = null,
) {
    Column(Modifier.width(PosterWidth)) {
        PosterCard(
            item, imageUrl, onClick, onFocused, modifier,
            badge = badge, badgeHighlight = badge?.startsWith("TOP") == true,
            showRating = true,
        )
        Spacer(Modifier.height(8.dp))
        match?.let { MatchText(it) }
        if (reason.isNotBlank()) {
            Text(
                reason,
                style = MaterialTheme.typography.labelMedium,
                color = Homex.TextTertiary,
                maxLines = if (match != null) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
            PosterCard(item, imageUrl, onClick, onFocused, modifier, showRating = true)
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
    /** Long press on OK: more actions ("Fjern fra Fortsæt med at se", …). */
    onLongClick: (() -> Unit)? = null,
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
            onLongClick = onLongClick,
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
