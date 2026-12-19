package dk.simon.plexhome.recommend

/**
 * The server mixes Danish and English genre tags ("Eventyr"/"Adventure", "Virkelighed "/"Reality",
 * trailing spaces included – seen in the recorded fixtures). Everything is mapped to one key.
 */
object Genres {

    private val synonyms: Map<String, String> = mapOf(
        "eventyr" to "adventure",
        "tegnefilm" to "animation",
        "anime" to "animation",
        "komedie" to "comedy",
        "kriminalitet" to "crime",
        "krimi" to "crime",
        "dokumentar" to "documentary",
        "familie" to "family",
        "børn" to "kids",
        "children" to "kids",
        "gyser" to "horror",
        "historie" to "history",
        "krig" to "war",
        "war & politics" to "war",
        "musik" to "music",
        "musical" to "music",
        "mysterium" to "mystery",
        "romantik" to "romance",
        "sci-fi" to "scifi",
        "science fiction" to "scifi",
        "sci-fi og fantasy" to "scifi",
        "sci-fi & fantasy" to "scifi",
        "virkelighed" to "reality",
        "talk show" to "talk",
        "biografi" to "biography",
        "tv film" to "tv movie",
    )

    fun canonical(tag: String): String {
        val key = tag.trim().lowercase()
        return synonyms[key] ?: key
    }

    fun canonical(tags: List<String>): List<String> = tags.map(::canonical).distinct()
}
