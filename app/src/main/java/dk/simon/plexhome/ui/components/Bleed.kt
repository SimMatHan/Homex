package dk.simon.plexhome.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Room on the left for a focused card's zoom and white outline: lists are widened [bleed] to the
 * left and get the same amount as content padding, so cards stay where they were but are no
 * longer clipped (it looked as if the side menu covered part of the first card).
 */
val RowBleed: Dp = 24.dp

fun Modifier.bleedStart(bleed: Dp = RowBleed): Modifier = layout { measurable, constraints ->
    val px = bleed.roundToPx()
    val widened = if (constraints.hasBoundedWidth) {
        constraints.copy(minWidth = constraints.minWidth + px, maxWidth = constraints.maxWidth + px)
    } else {
        constraints
    }
    val placeable = measurable.measure(widened)
    layout((placeable.width - px).coerceAtLeast(0), placeable.height) { placeable.place(-px, 0) }
}
