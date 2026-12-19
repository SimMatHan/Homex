package dk.simon.plexhome.ui.components

import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType

/** "1 t 54 min", "42 min". */
fun formatDuration(millis: Long?): String? {
    if (millis == null || millis <= 0) return null
    val totalMinutes = (millis / 60_000).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> "$minutes min"
        minutes == 0 -> "$hours t"
        else -> "$hours t $minutes min"
    }
}

/** "Resterende 1 t 12 min" for partially watched items. */
fun formatRemaining(item: MediaItem): String? {
    val duration = item.durationMillis ?: return null
    val offset = item.viewOffsetMillis ?: return null
    if (offset <= 0) return null
    return formatDuration(duration - offset)?.let { "$it tilbage" }
}

/** One line of facts for heroes and detail pages: "2023 · 1 t 54 min · 15 · Drama, Komedie". */
fun metaLine(item: MediaItem): String = buildList {
    // Season titles ("Sæson 2") are already shown as the subtitle, so they are not repeated here.
    if (item.type == MediaType.EPISODE) item.episodeLabel?.let(::add)
    item.year?.let { add(it.toString()) }
    if (item.type == MediaType.MOVIE || item.type == MediaType.EPISODE) formatDuration(item.durationMillis)?.let(::add)
    if (item.type == MediaType.SHOW) item.leafCount?.let { add("$it afsnit") }
    item.contentRating?.takeIf { it.isNotBlank() }?.let(::add)
    if (item.genres.isNotEmpty()) add(item.genres.take(3).joinToString(", "))
}.joinToString("  ·  ")
