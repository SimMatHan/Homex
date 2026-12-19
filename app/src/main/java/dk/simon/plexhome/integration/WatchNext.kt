package dk.simon.plexhome.integration

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a Watch Next card shows. Pure data, so the selection rules can be unit tested. */
data class WatchNextEntry(
    val ratingKey: String,
    val title: String,
    val episodeTitle: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val isEpisode: Boolean,
    val positionMillis: Long,
    val durationMillis: Long,
    val posterUri: String?,
    val lastEngagementMillis: Long,
) {
    val intentUri: String get() = deepLink(ratingKey)

    companion object {
        fun deepLink(ratingKey: String) = "plexhome://play/$ratingKey"

        /**
         * Only titles that are actually in progress: started (>1 min) and not finished (<90 %).
         * "Next episode" entries from Plex (no position) are skipped: Watch Next shows a progress
         * bar and that would be misleading.
         */
        fun from(item: MediaItem, posterUri: String?, nowMillis: Long): WatchNextEntry? {
            if (item.type != MediaType.MOVIE && item.type != MediaType.EPISODE) return null
            val position = item.viewOffsetMillis ?: return null
            val duration = item.durationMillis ?: return null
            if (position < 60_000 || duration <= 0 || position.toDouble() / duration >= 0.9) return null
            return WatchNextEntry(
                ratingKey = item.ratingKey,
                title = item.title,
                episodeTitle = item.episodeTitle,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                isEpisode = item.type == MediaType.EPISODE,
                positionMillis = position,
                durationMillis = duration,
                posterUri = posterUri,
                lastEngagementMillis = (item.lastViewedAt?.times(1000)) ?: nowMillis,
            )
        }
    }
}

/**
 * Publishes in-progress titles to Google TV's "Continue watching" row via the legacy Watch Next API
 * (androidx.tvprovider). Google has announced it loses support in the second half of 2027; its
 * successor (Engage SDK) needs Google allow-listing, which a sideloaded app will not get.
 * Our own programs are identified by internalProviderId = Plex ratingKey.
 */
class WatchNextPublisher(private val context: Context) {

    private val resolver get() = context.contentResolver

    /** Makes the row match exactly [entries]: inserts/updates them and removes everything else of ours. */
    suspend fun sync(entries: List<WatchNextEntry>) = withContext(Dispatchers.IO) {
        try {
            val existing = existingPrograms()
            val wanted = entries.associateBy { it.ratingKey }
            for ((ratingKey, id) in existing) {
                if (ratingKey !in wanted) {
                    resolver.delete(TvContractCompat.buildWatchNextProgramUri(id), null, null)
                }
            }
            for (entry in entries) {
                val values = program(entry).toContentValues()
                val id = existing[entry.ratingKey]
                if (id != null) {
                    resolver.update(TvContractCompat.buildWatchNextProgramUri(id), values, null, null)
                } else {
                    resolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                }
            }
            PlexLog.i("Watch Next: ${entries.size} published, ${existing.keys.count { it !in wanted }} removed")
        } catch (e: SecurityException) {
            PlexLog.w("Watch Next not allowed on this device", e)
        } catch (e: IllegalArgumentException) {
            PlexLog.w("Watch Next provider unavailable", e)
        }
    }

    /** Adds or updates one title (e.g. when the internal player stops halfway). */
    suspend fun upsert(entry: WatchNextEntry) = withContext(Dispatchers.IO) {
        runCatching {
            val id = existingPrograms()[entry.ratingKey]
            val values = program(entry).toContentValues()
            if (id != null) resolver.update(TvContractCompat.buildWatchNextProgramUri(id), values, null, null)
            else resolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
            PlexLog.i("Watch Next: upserted ${entry.ratingKey} at ${entry.positionMillis / 1000}s")
        }.onFailure { PlexLog.w("Watch Next upsert failed", it) }
    }

    /** Removes a finished title. */
    suspend fun remove(ratingKey: String) = withContext(Dispatchers.IO) {
        runCatching {
            existingPrograms()[ratingKey]?.let { id ->
                resolver.delete(TvContractCompat.buildWatchNextProgramUri(id), null, null)
                PlexLog.i("Watch Next: removed $ratingKey (watched)")
            }
        }.onFailure { PlexLog.w("Watch Next remove failed", it) }
    }

    /** ratingKey -> program id, for programs this app published. */
    @SuppressLint("RestrictedApi")
    private fun existingPrograms(): Map<String, Long> {
        val result = HashMap<String, Long>()
        resolver.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, WatchNextProgram.PROJECTION, null, null, null)
            ?.use { cursor ->
                while (cursor.moveToNext()) {
                    val program = WatchNextProgram.fromCursor(cursor)
                    val key = program.internalProviderId ?: continue
                    result[key] = program.id
                }
            }
        return result
    }

    private fun program(entry: WatchNextEntry): WatchNextProgram {
        val builder = WatchNextProgram.Builder()
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setType(
                if (entry.isEpisode) TvContractCompat.PreviewPrograms.TYPE_TV_EPISODE
                else TvContractCompat.PreviewPrograms.TYPE_MOVIE,
            )
            .setTitle(entry.title)
            .setLastPlaybackPositionMillis(entry.positionMillis.toInt())
            .setDurationMillis(entry.durationMillis.toInt())
            .setLastEngagementTimeUtcMillis(entry.lastEngagementMillis)
            .setInternalProviderId(entry.ratingKey)
            .setIntentUri(entry.intentUri.toUri())
        if (entry.isEpisode) {
            entry.episodeTitle?.let(builder::setEpisodeTitle)
            entry.seasonNumber?.let { builder.setSeasonNumber(it) }
            entry.episodeNumber?.let { builder.setEpisodeNumber(it) }
        }
        entry.posterUri?.let {
            builder.setPosterArtUri(Uri.parse(it))
            builder.setPosterArtAspectRatio(
                if (entry.isEpisode) TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9
                else TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3,
            )
        }
        return builder.build()
    }
}
