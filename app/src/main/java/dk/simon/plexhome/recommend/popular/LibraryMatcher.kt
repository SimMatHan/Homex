package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.pms.PmsApi
import dk.simon.plexhome.data.pms.toMediaItem
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.playback.MetadataProviderApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import java.text.Normalizer

/** A popular title that exists on the Plex server. */
data class MatchedTitle(val popular: PopularTitle, val item: MediaItem)

/** Remembers lookups (including misses) so each title is only resolved once in a while. */
interface MatchCache {
    fun get(key: String): CachedMatch?
    fun put(key: String, match: CachedMatch)
    fun save() {}
}

@Serializable
data class CachedMatch(
    /** Server ratingKey, or null when the server does not have the title. */
    val ratingKey: String?,
    val atMillis: Long,
)

/**
 * Finds popular titles on the Plex server. Both paths verified with curl:
 * - with a TMDB id: metadata.provider.plex.tv matches?guid=tmdb://… → plex:// guid →
 *   {server}/library/all?guid=plex://… (the server cannot filter by tmdb:// directly),
 * - without (Netflix Top 10 has titles only): {server}/hubs/search with an exact title match.
 */
class LibraryMatcher(
    private val provider: MetadataProviderApi,
    private val pms: () -> PmsApi,
    private val cache: MatchCache,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val requests = Semaphore(4)

    suspend fun match(titles: List<PopularTitle>): List<MatchedTitle> = coroutineScope {
        val api = pms()
        val results = titles.distinctBy { cacheKey(it) }.map { title ->
            async { requests.withPermit { resolve(title, api)?.let { MatchedTitle(title, it) } } }
        }.awaitAll().filterNotNull()
        cache.save()
        results
    }

    private suspend fun resolve(title: PopularTitle, api: PmsApi): MediaItem? {
        val key = cacheKey(title)
        val cached = cache.get(key)
        val age = cached?.let { clock() - it.atMillis }
        val fresh = when {
            cached == null || age == null -> false
            cached.ratingKey != null -> age < FOUND_TTL_MS
            else -> age < MISS_TTL_MS
        }
        if (fresh && cached != null) {
            val ratingKey = cached.ratingKey ?: return null
            // Re-read the item so watch state is current (cheap: one small request).
            return safely { api.metadata(ratingKey).mediaContainer.metadata.firstOrNull()?.toMediaItem() }
        }
        val item = safely { if (title.tmdbId != null) byTmdbId(title, api) else byTitle(title, api) }
        cache.put(key, CachedMatch(item?.ratingKey, clock()))
        return item
    }

    private suspend fun byTmdbId(title: PopularTitle, api: PmsApi): MediaItem? {
        val plexGuid = provider.matches("tmdb://${title.tmdbId}", title.type.plexType)
            .mediaContainer.metadata.firstOrNull()?.guid ?: return null
        val found = api.itemsByGuid(plexGuid).mediaContainer.metadata
            .firstOrNull { it.type == typeName(title) } ?: return null
        // The guid lookup has no `Rating` list; the full item has IMDb (also for shows).
        return safely { api.metadata(found.ratingKey).mediaContainer.metadata.firstOrNull()?.toMediaItem() }
            ?: found.toMediaItem()
    }

    private suspend fun byTitle(title: PopularTitle, api: PmsApi): MediaItem? {
        val wanted = normalise(title.title)
        return api.search(title.title).mediaContainer.hubs
            .filter { it.type == typeName(title) }
            .flatMap { it.metadata }
            .firstOrNull { normalise(it.title) == wanted && (title.year == null || it.year == null || it.year == title.year) }
            ?.toMediaItem()
    }

    private suspend fun <T> safely(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PlexLog.w("Library match failed: ${e.message}")
        null
    }

    companion object {
        const val FOUND_TTL_MS = 30L * 24 * 60 * 60 * 1000
        /** Misses expire sooner: the server keeps getting new titles. */
        const val MISS_TTL_MS = 7L * 24 * 60 * 60 * 1000

        private fun typeName(title: PopularTitle) = if (title.type == PopularType.MOVIE) "movie" else "show"

        internal fun cacheKey(title: PopularTitle): String =
            title.type.name + "|" + (title.tmdbId?.let { "tmdb:$it" } ?: "title:${normalise(title.title)}")

        /** Case, accents, punctuation and curly quotes ignored: "Gabby’s" == "Gabby's" == "gabbys". */
        internal fun normalise(title: String): String =
            Normalizer.normalize(title.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace(Regex("[^a-z0-9æøå ]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}
