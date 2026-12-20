package dk.simon.plexhome.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dk.simon.plexhome.ui.theme.Homex

private val ButtonShape = RoundedCornerShape(8.dp)

/**
 * Streaming-app style button: [primary] is solid white with dark text (the "Afspil" button),
 * secondary is translucent and turns white when focused.
 */
@Composable
fun HxButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.focusOnHover(),
        shape = ButtonDefaults.shape(ButtonShape),
        scale = ButtonDefaults.scale(focusedScale = 1.06f),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        colors = if (primary) {
            ButtonDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.92f),
                contentColor = Color.Black,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            )
        } else {
            ButtonDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.16f),
                contentColor = Homex.TextPrimary,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            )
        },
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** Small label on artwork: brand gradient for rankings ("TOP 3"), dark glass otherwise. */
@Composable
fun HxBadge(text: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Box(
        modifier
            .clip(RoundedCornerShape(5.dp))
            .then(
                if (highlight) Modifier.background(Homex.BrandGradient)
                else Modifier.background(Color.Black.copy(alpha = 0.68f)),
            )
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = 0.4.sp)
    }
}

/** Metadata chips under a title: "2015 · 2 t 11 min · [11] · Action". Rating gets an outline box. */
@Composable
fun HxMetaRow(
    parts: List<String>,
    rating: String? = null,
    modifier: Modifier = Modifier,
    /** IMDb/TMDB score, shown as a chip after the metadata. */
    score: dk.simon.plexhome.domain.ExternalRating? = null,
    /** Rotten Tomatoes critics %. */
    criticScore: Int? = null,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        parts.forEachIndexed { index, part ->
            if (index > 0) Text("•", color = Homex.TextTertiary, fontSize = 12.sp)
            Text(part, style = MaterialTheme.typography.titleSmall, color = Homex.TextSecondary)
        }
        if (!rating.isNullOrBlank()) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(rating.removePrefix("dk/"), style = MaterialTheme.typography.labelMedium, color = Homex.TextPrimary)
            }
        }
        score?.let { RatingChip(it, large = true) }
        criticScore?.let { CriticChip(it) }
    }
}
