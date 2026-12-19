package dk.simon.plexhome.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "session")

/**
 * Persists the Plex client identifier, account token and selected server.
 * Tokens live only here (app-private storage), never in source or git.
 */
class SessionStore(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.sessionDataStore)

    val session: Flow<Session> = dataStore.data.map { it.toSession() }

    /** Stable per-install id sent as X-Plex-Client-Identifier. Generated once. */
    suspend fun clientIdentifier(): String {
        dataStore.data.first()[Keys.CLIENT_ID]?.let { return it }
        var id = ""
        dataStore.edit { prefs ->
            id = prefs[Keys.CLIENT_ID] ?: UUID.randomUUID().toString().also { prefs[Keys.CLIENT_ID] = it }
        }
        return id
    }

    suspend fun current(): Session = session.first()

    suspend fun saveAccountToken(token: String) {
        dataStore.edit { it[Keys.ACCOUNT_TOKEN] = token }
    }

    suspend fun saveServer(server: ServerConfig) {
        dataStore.edit {
            it[Keys.SERVER_NAME] = server.name
            it[Keys.MACHINE_ID] = server.machineIdentifier
            it[Keys.SERVER_URI] = server.uri
            it[Keys.SERVER_TOKEN] = server.accessToken
            it[Keys.CONNECTION_KIND] = server.connectionKind.name
        }
    }

    /** Logs out but keeps the client identifier so plex.tv sees the same device. */
    suspend fun clear() {
        dataStore.edit { prefs ->
            Keys.SESSION_KEYS.forEach { prefs.remove(it) }
        }
    }

    private fun Preferences.toSession(): Session {
        val server = run {
            val uri = this[Keys.SERVER_URI] ?: return@run null
            val token = this[Keys.SERVER_TOKEN] ?: return@run null
            ServerConfig(
                name = this[Keys.SERVER_NAME].orEmpty(),
                machineIdentifier = this[Keys.MACHINE_ID].orEmpty(),
                uri = uri,
                accessToken = token,
                connectionKind = this[Keys.CONNECTION_KIND]
                    ?.let { runCatching { ConnectionKind.valueOf(it) }.getOrNull() }
                    ?: ConnectionKind.MANUAL,
            )
        }
        return Session(accountToken = this[Keys.ACCOUNT_TOKEN], server = server)
    }

    private object Keys {
        val CLIENT_ID = stringPreferencesKey("client_identifier")
        val ACCOUNT_TOKEN = stringPreferencesKey("account_token")
        val SERVER_NAME = stringPreferencesKey("server_name")
        val MACHINE_ID = stringPreferencesKey("server_machine_identifier")
        val SERVER_URI = stringPreferencesKey("server_uri")
        val SERVER_TOKEN = stringPreferencesKey("server_token")
        val CONNECTION_KIND = stringPreferencesKey("server_connection_kind")
        val SESSION_KEYS = listOf(ACCOUNT_TOKEN, SERVER_NAME, MACHINE_ID, SERVER_URI, SERVER_TOKEN, CONNECTION_KIND)
    }
}
