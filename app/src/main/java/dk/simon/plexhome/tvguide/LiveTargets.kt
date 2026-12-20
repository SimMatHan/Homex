package dk.simon.plexhome.tvguide

/** Where a channel can be watched live: an app, and a link into it when one is known. */
data class LiveTarget(
    val appName: String,
    val packageName: String,
    /** Opened with the app's package; null = just start the app. */
    val uri: String? = null,
    /** Other packages of the same service. */
    val altPackages: List<String> = emptyList(),
)

/**
 * The channels the guide shows – the ones the household actually has – and how to watch each
 * live. Links were checked on the TV with
 * `cmd package resolve-activity --brief -a android.intent.action.VIEW -d <url> <package>`:
 * - DRTV: `https://www.dr.dk/drtv/kanal/{slug}` starts the channel directly (tried on the TV).
 * - Norlys Play (package `com.teracom.dk.boxerplay`, formerly Boxer Play) only has
 *   `norlysplay://tvguide` and `norlysplay://frontpage`; there is no link to a single channel,
 *   so "Se live" opens Norlys Play's own TV guide, where the channel is picked.
 */
object LiveTargets {
    private val drtv = { slug: String -> LiveTarget("DRTV", "dk.dr.tvplayer", "https://www.dr.dk/drtv/kanal/$slug") }
    private val norlys = LiveTarget("Norlys Play", "com.teracom.dk.boxerplay", "norlysplay://tvguide")

    /** TVTid channel id → live target, in display order. */
    val channels: List<Pair<String, LiveTarget>> = listOf(
        "1" to drtv("dr1_20875"),
        "2" to drtv("dr2_20876"),
        "10153" to drtv("dr-ramasjang_20892"),
        "6" to norlys, // TV3+
        "156" to norlys, // TV3 Sport
        "12948" to norlys, // TV3 Max
        "695" to norlys, // See
    )

    fun forChannel(id: String): LiveTarget? = channels.firstOrNull { it.first == id }?.second
}
