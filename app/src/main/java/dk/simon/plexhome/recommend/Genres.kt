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
        "action og eventyr" to "action",
        "action/eventyr" to "action",
        "comedia" to "comedy",
        "sæbe" to "soap",
        "snakke" to "talk",
        "nyhed" to "news",
        "krig & politik" to "war",
    )

    /** Danish labels for the filter menu; unknown genres keep their own (trimmed) name. */
    private val danishLabels: Map<String, String> = mapOf(
        "action" to "Action", "adventure" to "Eventyr", "animation" to "Animation", "comedy" to "Komedie",
        "crime" to "Krimi", "documentary" to "Dokumentar", "drama" to "Drama", "family" to "Familie",
        "fantasy" to "Fantasy", "horror" to "Gyser", "history" to "Historie", "kids" to "Børn",
        "music" to "Musik", "mystery" to "Mysterium", "reality" to "Reality", "romance" to "Romantik",
        "scifi" to "Sci-fi", "thriller" to "Thriller", "war" to "Krig", "western" to "Western",
        "sport" to "Sport", "biography" to "Biografi", "talk" to "Talkshow", "soap" to "Sæbeopera",
        "news" to "Nyheder", "game show" to "Gameshow", "tv movie" to "TV-film", "short" to "Kortfilm",
        "suspense" to "Spænding", "travel" to "Rejser", "food" to "Mad", "indie" to "Indie",
        "mini-series" to "Miniserie", "martial arts" to "Kampsport", "home and garden" to "Hus og have",
        "awards show" to "Prisuddeling", "film-noir" to "Film noir", "podcast" to "Podcast",
    )

    fun danishLabel(canonical: String, fallback: String): String =
        danishLabels[canonical] ?: fallback.trim().replaceFirstChar { it.uppercase() }

    fun canonical(tag: String): String {
        val key = tag.trim().lowercase()
        return synonyms[key] ?: key
    }

    fun canonical(tags: List<String>): List<String> = tags.map(::canonical).distinct()
}
