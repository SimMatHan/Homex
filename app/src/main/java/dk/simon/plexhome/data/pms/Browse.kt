package dk.simon.plexhome.data.pms

import dk.simon.plexhome.domain.Library
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.recommend.Genres

/** One genre in the filter menu; Danish/English duplicates are merged and OR-combined. */
data class GenreOption(val label: String, val keys: Set<String>)

enum class SortOption(val plexSort: String, val label: String) {
    NEWEST("addedAt:desc", "Nyligt tilføjet"),
    RELEASED("year:desc", "Nyeste udgivelser"),
    TITLE("titleSort", "Titel A–Å"),
    RATING("audienceRating:desc", "Bedst bedømt"),
}

/** Everything the Film/Serier filter bar can set. */
data class BrowseQuery(
    val type: LibraryType,
    /** null = all libraries of [type] (slower without other filters, ~5 s on this server). */
    val libraryId: String? = null,
    val genre: GenreOption? = null,
    /** First year of the decade, e.g. 1990. */
    val decade: Int? = null,
    val sort: SortOption = SortOption.NEWEST,
    val unwatchedOnly: Boolean = false,
    val title: String = "",
) {
    val isFiltered: Boolean get() = genre != null || decade != null || unwatchedOnly || title.isNotBlank()

    /** Plex query parameters, all verified with curl against the server. */
    fun filters(): Map<String, String> = buildMap {
        put("sort", sort.plexSort)
        genre?.let { put("genre", it.keys.sorted().joinToString(",")) }
        decade?.let { put("decade", it.toString()) }
        if (unwatchedOnly) put("unwatched", "1")
        title.trim().takeIf { it.isNotEmpty() }?.let { put("title", it) }
    }
}

/** Filtered, paged browsing for the Film and Serier tabs. */
class BrowseRepository(private val api: PmsApi) {

    suspend fun page(query: BrowseQuery, start: Int, size: Int): Page<MediaItem> {
        val response = if (query.libraryId == null) {
            api.allItems(if (query.type == LibraryType.MOVIE) 1 else 2, query.filters(), start, size)
        } else {
            api.filteredSectionItems(query.libraryId, query.filters(), start, size)
        }
        val container = response.mediaContainer
        return Page(container.metadata.map { it.toMediaItem() }, container.offset ?: start, container.totalSize ?: container.size)
    }

    /**
     * Genres of the given libraries, merged by meaning ("Action", "Action og eventyr" and
     * "Action/Eventyr" become one "Action" entry with three tag keys), sorted by Danish label.
     */
    suspend fun genres(libraries: List<Library>): List<GenreOption> {
        val directories = libraries.flatMap { library ->
            runCatching { api.sectionGenres(library.id).mediaContainer.directories }.getOrDefault(emptyList())
        }
        return mergeGenres(directories.map { it.title to it.key })
    }

    companion object {
        internal fun mergeGenres(genres: List<Pair<String, String>>): List<GenreOption> =
            genres
                .groupBy { (title, _) -> Genres.canonical(title) }
                .map { (canonical, entries) ->
                    GenreOption(Genres.danishLabel(canonical, entries.first().first), entries.map { it.second }.toSet())
                }
                .sortedBy { it.label.lowercase() }

        val Decades: List<Int> = (2020 downTo 1950 step 10).toList()
    }
}
