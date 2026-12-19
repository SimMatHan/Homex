package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.PlexLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/** Library match results on disk (survive app restarts), see [LibraryMatcher]. */
class FileMatchCache(private val file: File, private val json: Json) : MatchCache {

    private val entries: MutableMap<String, CachedMatch> by lazy {
        runCatching {
            if (file.exists()) json.decodeFromString(serializer, file.readText()).toMutableMap() else mutableMapOf()
        }.getOrElse { mutableMapOf() }
    }

    @Synchronized
    override fun get(key: String) = entries[key]

    @Synchronized
    override fun put(key: String, match: CachedMatch) {
        entries[key] = match
    }

    /** "Ryd cache": forget all matches, in memory and on disk. */
    @Synchronized
    fun clear() {
        entries.clear()
        file.delete()
    }

    @Synchronized
    override fun save() {
        runCatching { file.writeText(json.encodeToString(serializer, entries)) }
            .onFailure { PlexLog.w("Could not save match cache", it) }
    }

    private companion object {
        val serializer = MapSerializer(String.serializer(), CachedMatch.serializer())
    }
}

@Serializable
private data class CachedList(val atMillis: Long, val titles: List<PopularTitle>)

/** Keeps a [PopularList] on disk for [maxAgeMillis]; falls back to the stale copy if fetching fails. */
class CachedPopularList(
    private val file: File,
    private val json: Json,
    private val maxAgeMillis: Long,
    private val clock: () -> Long = System::currentTimeMillis,
    private val delegate: PopularList,
) : PopularList {

    override suspend fun fetch(): List<PopularTitle> {
        val stored = runCatching { json.decodeFromString<CachedList>(file.readText()) }.getOrNull()
        if (stored != null && clock() - stored.atMillis < maxAgeMillis) return stored.titles
        return runCatching { delegate.fetch() }
            .onSuccess { titles ->
                if (titles.isNotEmpty()) {
                    runCatching { file.writeText(json.encodeToString(CachedList.serializer(), CachedList(clock(), titles))) }
                }
            }
            .getOrElse { error ->
                PlexLog.w("Popular list ${file.name} failed, using cached copy", error)
                stored?.titles ?: emptyList()
            }
    }
}
