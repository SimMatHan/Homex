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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.recommend.Recommendation
import dk.simon.plexhome.recommend.popular.PopularSource
import dk.simon.plexhome.ui.theme.Homex

val SpotlightWidth = 300.dp
private val SpotlightShape = RoundedCornerShape(12.dp)

/** Each service's own colour for its tag (the name is always written out; no logos). */
fun serviceColor(service: PopularSource?): Color = when (service) {
    PopularSource.NETFLIX, PopularSource.NETFLIX_TOP10 -> Color(0xFFE50914)
    PopularSource.PRIME -> Color(0xFF00A8E1)
    PopularSource.HBO -> Color(0xFF3B33FF)
    PopularSource.VIAPLAY -> Color(0xFFD1007A)
    PopularSource.TV2_PLAY -> Color(0xFFF2600C)
    PopularSource.DR_TV -> Color(0xFF4A4A57)
    PopularSource.TRENDING, null -> Homex.Violet
}

fun serviceByLabel(label: String?): PopularSource? = PopularSource.entries.firstOrNull { it.label == label }

/** Small solid tag with a service name: "HBO Max". */
@Composable
fun ServiceTag(label: String, color: Color, modifier: Modifier = Modifier, large: Boolean = false) {
    Box(
        modifier
            .clip(RoundedCornerShape(if (large) 6.dp else 5.dp))
            .background(color)
            .padding(horizontal = if (large) 10.dp else 7.dp, vertical = if (large) 3.dp else 2.dp),
    ) {
        Text(
            label.uppercase(),
            color = Color.White,
            fontSize = if (large) 14.sp else 12.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.6.sp,
        )
    }
}

/** "97 % match" in the match colour. */
@Composable
fun MatchText(match: Int, modifier: Modifier = Modifier) {
    Text(
        "$match % match",
        modifier = modifier,
        color = Homex.Match,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}

/**
 * "Udvalgt til dig": a wide artwork card with the title logo on the artwork, the service it is
 * popular on, and match + reason below.
 */
@Composable
fun SpotlightCard(
    rec: Recommendation,
    imageUrls: ImageUrls,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = rec.item
    Column(Modifier.width(SpotlightWidth)) {
        Card(
            onClick = onClick,
            modifier = modifier
                .width(SpotlightWidth)
                .aspectRatio(16f / 9f)
                .onFocusChanged { if (it.isFocused) onFocused() }
                .focusOnHover(),
            shape = CardDefaults.shape(SpotlightShape),
            scale = CardDefaults.scale(focusedScale = 1.06f),
            border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Homex.Focus), shape = SpotlightShape)),
            colors = CardDefaults.colors(containerColor = Homex.SurfaceRaised),
        ) {
            Box(Modifier.fillMaxSize()) {
                val art = imageUrls.spotlight(item.backdropPath ?: item.landscapePath)
                if (art != null) {
                    AsyncImage(art, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f))),
                )
                val logo = imageUrls.logo(item.logoPath)
                Box(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 12.dp, end = 14.dp)) {
                    if (logo != null) {
                        AsyncImage(
                            logo,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.BottomStart,
                            modifier = Modifier.widthIn(max = 160.dp).heightIn(max = 52.dp),
                        )
                    } else {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                    when {
                        rec.top10Rank != null -> HxBadge("TOP ${rec.top10Rank}", highlight = true)
                        rec.service != null -> ServiceTag(rec.service, serviceColor(serviceByLabel(rec.service)))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            rec.match?.let {
                MatchText(it)
                Spacer(Modifier.width(10.dp))
            }
            item.externalRating?.let {
                RatingChip(it)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                listOfNotNull(item.year?.toString(), item.genres.firstOrNull()?.trim()).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                color = Homex.TextSecondary,
                maxLines = 1,
            )
        }
        if (rec.reason.isNotBlank()) {
            Text(
                rec.reason,
                style = MaterialTheme.typography.bodySmall,
                color = Homex.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
