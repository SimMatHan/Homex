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

    private companion object {
        val PREFERRED_PLAYBACK = stringPreferencesKey("preferred_playback")
    }
}
