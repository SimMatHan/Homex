package dk.simon.plexhome.tvguide

/** Where a channel can be watched live: an app, and a link into it when one is known. */
data class LiveTarget(
    val appName: String,
    val packageName: String,
    /** Opened with the app's package; null = just start the app. */
    val uri: String? = null,
    /** Other packages of the same service (HBO Max has an old and a new app). */
    val altPackages: List<String> = emptyList(),
)

/**
 * The channels the guide shows, in TVTid's order, and how to watch each live. Links are only used
 * where the app declares them (read from the installed apps' intent filters) and the web address
 * exists:
 * - DRTV: `https://www.dr.dk/drtv/kanal/{slug}` – opens the channel (web pages verified, 200).
 * - TV 2 Play: no channel links (checked with `cmd package resolve-activity` on the TV): opened.
 * - Viaplay: `https://viaplay.dk/kanaler` – resolves to the app (it asks for a profile first).
 * - Kanal 4/5, 6'eren, Canal 9 live in HBO Max, which has no known channel link: the app is opened.
 */
object LiveTargets {
    private val drtv = { slug: String -> LiveTarget("DRTV", "dk.dr.tvplayer", "https://www.dr.dk/drtv/kanal/$slug") }
    // TV 2 Play only accepts http://tv2play.dk/start (= its front page), so the app is just opened.
    private val tv2 = LiveTarget("TV 2 Play", "dk.tv2.tv2playtv", null)
    private val viaplay = LiveTarget("Viaplay", "com.viaplay.android", "https://viaplay.dk/kanaler")
    private val hboMax = LiveTarget("HBO Max", "com.wbd.stream", null, altPackages = listOf("com.hbo.hbonow"))

    /** TVTid channel id → live target, in display order. */
    val channels: List<Pair<String, LiveTarget>> = listOf(
        "1" to drtv("dr1_20875"),
        "3" to tv2,
        "5" to viaplay,
        "2" to drtv("dr2_20876"),
        "133" to tv2, // TV 2 News
        "7" to hboMax, // Kanal 5
        "10066" to hboMax, // 6'eren
        "31" to tv2, // TV 2 Charlie
        "6" to viaplay, // TV3+
        "8" to hboMax, // Kanal 4
        "12566" to tv2, // TV 2 Fri
        "4" to tv2, // TV 2 Echo
        "10093" to viaplay, // TV3 Puls
        "77" to tv2, // TV 2 Sport
        "2147483561" to tv2, // TV 2 Sport X
        "156" to viaplay, // TV3 Sport
        "10153" to drtv("dr-ramasjang_20892"),
        "10111" to hboMax, // Canal 9
    )

    fun forChannel(id: String): LiveTarget? = channels.firstOrNull { it.first == id }?.second
}
