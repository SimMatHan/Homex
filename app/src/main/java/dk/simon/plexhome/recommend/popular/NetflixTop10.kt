package dk.simon.plexhome.recommend.popular

import dk.simon.plexhome.PlexLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.BufferedSource

/**
 * Netflix's official weekly Top 10 per country (public TSV, ~33 MB for all countries; verified).
 * Columns: country_name, country_iso2, week, category (Films|TV), weekly_rank, show_title,
 * season_title, cumulative_weeks_in_top_10. Newest week first is not guaranteed, so we pick the max.
 */
object NetflixTop10Parser {

    /** Reads line by line so the 33 MB file never sits in memory; keeps only [country]'s newest week. */
    fun parse(source: BufferedSource, country: String = "DK"): List<PopularTitle> {
        val rows = mutableListOf<List<String>>()
        var header = true
        while (true) {
            val line = source.readUtf8Line() ?: break
            if (header) {
                header = false
                continue
            }
            // Cheap pre-filter before splitting: "Denmark\tDK\t…"
            if (!line.contains("\t$country\t")) continue
            val cols = line.split('\t')
            if (cols.size >= 6 && cols[1] == country) rows += cols
        }
        val latestWeek = rows.maxOfOrNull { it[2] } ?: return emptyList()
        return rows
            .filter { it[2] == latestWeek }
            .mapNotNull { cols ->
                val type = when (cols[3]) {
                    "Films" -> PopularType.MOVIE
                    "TV" -> PopularType.SHOW
                    else -> return@mapNotNull null
                }
                PopularTitle(
                    title = cols[5].trim(),
                    type = type,
                    source = PopularSource.NETFLIX_TOP10,
                    rank = cols[4].toIntOrNull() ?: 10,
                )
            }
            // A show can be in the list with two seasons; keep its best rank.
            .groupBy { it.type to it.title.lowercase() }
            .map { (_, titles) -> titles.minBy { it.rank } }
            .sortedWith(compareBy({ it.type }, { it.rank }))
    }
}

class NetflixTop10Source(
    private val okHttp: OkHttpClient,
    private val url: String = URL,
) {
    suspend fun fetch(country: String = "DK"): List<PopularTitle> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        okHttp.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Netflix Top 10: HTTP ${response.code}" }
            NetflixTop10Parser.parse(response.body.source(), country)
        }.also { PlexLog.i("Netflix Top 10 ($country): ${it.size} titles") }
    }

    companion object {
        const val URL = "https://www.netflix.com/tudum/top10/data/all-weeks-countries.tsv"
    }
}
