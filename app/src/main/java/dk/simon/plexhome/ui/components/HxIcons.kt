package dk.simon.plexhome.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Small line icons drawn on a 24×24 grid (no icon library needed). Stroke style keeps them
 * crisp at TV distance; tint with the `Icon` color.
 */
object HxIcons {
    private fun icon(name: String, filled: Boolean = false, block: PathBuilder.() -> Unit) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            if (filled) {
                path(fill = SolidColor(Color.White), pathBuilder = block)
            } else {
                path(
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    pathBuilder = block,
                )
            }
        }.build()

    val Home = icon("home") {
        moveTo(3f, 11f); lineTo(12f, 3.5f); lineTo(21f, 11f)
        moveTo(5.5f, 9f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9f)
        moveTo(10f, 20f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
    }

    val Search = icon("search") {
        moveTo(10.5f, 4f)
        arcTo(6.5f, 6.5f, 0f, true, true, 10.49f, 4f)
        moveTo(15.5f, 15.5f); lineTo(20.5f, 20.5f)
    }

    val ChevronDown = icon("chevron-down") {
        moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
    }

    /** Broadcast waves around a dot: TV-guide / live. */
    val Live = icon("live") {
        moveTo(12f, 10.5f); arcTo(1.5f, 1.5f, 0f, true, true, 11.99f, 10.5f)
        moveTo(8.5f, 8.5f); arcTo(5f, 5f, 0f, false, false, 8.5f, 15.5f)
        moveTo(15.5f, 8.5f); arcTo(5f, 5f, 0f, false, true, 15.5f, 15.5f)
        moveTo(5.6f, 5.6f); arcTo(9f, 9f, 0f, false, false, 5.6f, 18.4f)
        moveTo(18.4f, 5.6f); arcTo(9f, 9f, 0f, false, true, 18.4f, 18.4f)
    }

    val Close = icon("close") {
        moveTo(6f, 6f); lineTo(18f, 18f)
        moveTo(18f, 6f); lineTo(6f, 18f)
    }

    /** Circle with a minus: "Fjern fra …". */
    val Remove = icon("remove") {
        moveTo(12f, 3f)
        arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
        moveTo(8f, 12f); lineTo(16f, 12f)
    }

    val Check = icon("check") {
        moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f)
    }

    val Movie = icon("movie") {
        moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 19f); lineTo(4f, 19f); close()
        moveTo(4f, 10f); lineTo(20f, 10f)
        moveTo(8f, 6f); lineTo(10f, 10f)
        moveTo(13f, 6f); lineTo(15f, 10f)
    }

    val Tv = icon("tv") {
        moveTo(3f, 7f); lineTo(21f, 7f); lineTo(21f, 18f); lineTo(3f, 18f); close()
        moveTo(8f, 3f); lineTo(12f, 7f); lineTo(16f, 3f)
        moveTo(8f, 21f); lineTo(16f, 21f)
    }

    val Settings = icon("settings") {
        moveTo(12f, 9f)
        arcTo(3f, 3f, 0f, true, true, 11.99f, 9f)
        moveTo(12f, 2.5f); lineTo(12f, 5f)
        moveTo(12f, 19f); lineTo(12f, 21.5f)
        moveTo(2.5f, 12f); lineTo(5f, 12f)
        moveTo(19f, 12f); lineTo(21.5f, 12f)
        moveTo(5.3f, 5.3f); lineTo(7.1f, 7.1f)
        moveTo(16.9f, 16.9f); lineTo(18.7f, 18.7f)
        moveTo(5.3f, 18.7f); lineTo(7.1f, 16.9f)
        moveTo(16.9f, 7.1f); lineTo(18.7f, 5.3f)
    }

    val Play = icon("play", filled = true) {
        moveTo(7f, 4.5f); lineTo(19.5f, 12f); lineTo(7f, 19.5f); close()
    }

    val Info = icon("info") {
        moveTo(12f, 3f)
        arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
        moveTo(12f, 11f); lineTo(12f, 16.5f)
        moveTo(12f, 7.6f); lineTo(12f, 7.7f)
    }

    val Restart = icon("restart") {
        moveTo(4f, 12f)
        arcTo(8f, 8f, 0f, true, false, 6.4f, 6.3f)
        moveTo(4f, 4f); lineTo(4f, 8f); lineTo(8f, 8f)
    }
}
