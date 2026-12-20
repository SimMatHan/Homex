package dk.simon.plexhome.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import dk.simon.plexhome.domain.ExternalRating
import dk.simon.plexhome.domain.RatingSource
import java.util.Locale

private val ImdbYellow = Color(0xFFF5C518)
private val TmdbTeal = Color(0xFF01B4E4)
private val TomatoRed = Color(0xFFFA320A)
private val Danish = Locale.forLanguageTag("da-DK")

/** 8.9 → "8,9". */
fun scoreText(value: Double): String = String.format(Danish, "%.1f", value)

/** "IMDb 8,9" (yellow, like IMDb's own badge) or "TMDB 8,7" (teal). */
@Composable
fun RatingChip(rating: ExternalRating, modifier: Modifier = Modifier, large: Boolean = false) {
    val imdb = rating.source == RatingSource.IMDB
    Box(
        modifier
            .background(if (imdb) ImdbYellow else TmdbTeal, RoundedCornerShape(5.dp))
            .padding(horizontal = if (large) 7.dp else 6.dp, vertical = if (large) 2.dp else 1.dp),
    ) {
        Text(
            "${rating.source.label} ${scoreText(rating.value)}",
            color = if (imdb) Color.Black else Color.White,
            fontSize = if (large) 14.sp else 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Rotten Tomatoes critics: "RT 96 %". */
@Composable
fun CriticChip(score: Int, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(TomatoRed, RoundedCornerShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("RT $score %", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
    }
}
