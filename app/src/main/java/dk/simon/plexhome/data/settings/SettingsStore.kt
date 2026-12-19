package dk.simon.plexhome.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dk.simon.plexhome.playback.PlaybackStrategy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** What feeds the "Til dig" and Top 10 rows on Hjem. */
enum class ForYouMode(val label: String, val description: String) {
    POPULAR(
        "Populært + din smag",
        "Top 10 i Danmark og det populære på Netflix, Prime, HBO Max, Viaplay, TV 2 Play og DR – blandet med det, du ser.",
    ),
    TASTE("Kun din smag", "Bygger kun på det, du har set på serveren. Ingen Top 10-rækker."),
    OFF("Slået fra", "Ingen \"Til dig\"- eller Top 10-rækker på Hjem."),
}

/** User preferences that are not part of the login session (kept on logout). */
class SettingsStore(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    val preferredPlayback: Flow<PlaybackStrategy> = dataStore.data.map { prefs ->
        prefs[PREFERRED_PLAYBACK]?.let { runCatching { PlaybackStrategy.valueOf(it) }.getOrNull() }
            ?: PlaybackStrategy.DefaultOrder.first()
    }

    suspend fun playbackChain(): List<PlaybackStrategy> = PlaybackStrategy.chainFor(preferredPlayback.first())

    suspend fun setPreferredPlayback(strategy: PlaybackStrategy) {
        dataStore.edit { it[PREFERRED_PLAYBACK] = strategy.name }
    }

    val forYouMode: Flow<ForYouMode> = dataStore.data.map { prefs ->
        prefs[FOR_YOU_MODE]?.let { runCatching { ForYouMode.valueOf(it) }.getOrNull() } ?: ForYouMode.POPULAR
    }

    suspend fun setForYouMode(mode: ForYouMode) {
        dataStore.edit { it[FOR_YOU_MODE] = mode.name }
    }

    private companion object {
        val PREFERRED_PLAYBACK = stringPreferencesKey("preferred_playback")
        val FOR_YOU_MODE = stringPreferencesKey("for_you_mode")
    }
}
