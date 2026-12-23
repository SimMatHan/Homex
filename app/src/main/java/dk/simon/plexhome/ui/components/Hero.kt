package dk.simon.plexhome.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.ui.theme.Homex

/** The title as its logo artwork (Plex clearLogo) when available, else as large text. */
@Composable
fun TitleLogo(item: MediaItem, imageUrls: ImageUrls, maxHeight: Dp, textLarge: Boolean = true) {
    val logo = imageUrls.logo(item.logoPath)
    key(item.ratingKey) {
        var failed by remember { mutableStateOf(false) }
        if (logo != null && !failed) {
            AsyncImage(
                model = logo,
                contentDescription = item.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                onError = { failed = true },
                modifier = Modifier.heightIn(max = maxHeight).widthIn(max = 460.dp),
            )
        } else {
            Text(
                item.title,
                style = if (textLarge) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineLarge,
                color = Homex.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Facts for an item as chips: year, length/episodes, genres; content rating separately. */
fun metaParts(item: MediaItem): List<String> = buildList {
    if (item.type == MediaType.EPISODE) item.episodeLabel?.let(::add)
    item.year?.let { add(it.toString()) }
    if (item.type == MediaType.MOVIE || item.type == MediaType.EPISODE) formatDuration(item.durationMillis)?.let(::add)
    if (item.type == MediaType.SHOW) item.leafCount?.let { add("$it afsnit") }
    if (item.genres.isNotEmpty()) add(item.genres.take(2).joinToString(" · "))
}

/**
 * Text part of the hero: logo/title, facts, synopsis. [compact] is used while browsing rows
 * (less text, so more rows fit).
 */
@Composable
fun HeroText(item: MediaItem, imageUrls: ImageUrls, compact: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(0.5f)) {
        Box(Modifier.height(if (compact) 64.dp else 110.dp), contentAlignment = Alignment.BottomStart) {
            TitleLogo(item, imageUrls, maxHeight = if (compact) 64.dp else 110.dp, textLarge = !compact)
        }
        if (item.type == MediaType.EPISODE) {
            item.episodeTitle?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = Homex.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(10.dp))
        HxMetaRow(
            metaParts(item) + listOfNotNull(formatRemaining(item)),
            rating = item.contentRating,
            score = item.externalRating,
            criticScore = item.criticScore,
            // The text column is half the screen; the metadata line may run on over the artwork
            // instead of squeezing the score chips onto several lines.
            modifier = Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true),
        )
        item.summary?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                color = Homex.TextSecondary,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
