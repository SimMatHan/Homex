package dk.simon.plexhome

import kotlinx.serialization.json.Json

/** Recorded (and anonymised) Plex responses from app/src/test/resources/fixtures. */
object Fixtures {
    fun read(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) { "Missing fixture $name" }.readText()

    /** Same settings as the app's Json instance in AppContainer. */
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }
}
