package dk.simon.plexhome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.domain.MediaItem

val PosterWidth = 100.dp
val LandscapeWidth = 172.dp
private val CardShape = RoundedCornerShape(10.dp)

/**
 * Requests focus when a pointer (mouse / LG Magic Remote style pointer) hovers the element,
 * so hover and D-pad focus behave the same.
 */
/** requestFocus() throws if the node is not laid out yet; on TV that is never worth a crash. */
fun FocusRequester.tryRequestFocus(): Boolean =
    try {
        requestFocus()
        true
    } catch (_: IllegalStateException) {
        false
    }

@Composable
fun Modifier.focusOnHover(): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val requester = remember { FocusRequester() }
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(hovered) { if (hovered) requester.tryRequestFocus() }
    return this.focusRequester(requester).hoverable(interaction)
}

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
            focusedBorder = Border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), shape = CardShape),
        ),
        colors = CardDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Title shown behind the image: visible while loading or if there is no artwork.
            Text(
                placeholderTitle,
                style = MaterialTheme.typography.labelLarge,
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
                if (item.isWatched) WatchedBadge(Modifier.align(Alignment.TopEnd))
                item.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
            }
        },
    )
}

/** Poster with the recommendation reason underneath ("Fordi du så …"). */
@Composable
fun RecommendationCard(
    item: MediaItem,
    reason: String,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(Modifier.width(PosterWidth)) {
        PosterCard(item, imageUrl, onClick, onFocused, modifier)
        Spacer(Modifier.height(6.dp))
        Text(
            reason,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 16:9 card with title underneath, used for "Fortsæt med at se". */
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
                    item.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
                }
            },
        )
        Spacer(Modifier.height(6.dp))
        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val sub = item.episodeLabel?.let { label -> listOfNotNull(label, item.episodeTitle).joinToString("  ") }
            ?: item.year?.toString()
        if (sub != null) {
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(5.dp)
            .background(Color.Black.copy(alpha = 0.55f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress)
                .height(5.dp)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun WatchedBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text("✓", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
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
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    ),
                ),
            ),
    )
}
