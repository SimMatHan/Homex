package dk.simon.plexhome.data.pms

import dk.simon.plexhome.data.PlexHeadersInterceptor
import dk.simon.plexhome.data.model.IdentityResponse
import dk.simon.plexhome.data.model.ServerRootResponse
import dk.simon.plexhome.data.plextv.CandidateConnection
import dk.simon.plexhome.data.plextv.ConnectionProber
import dk.simon.plexhome.data.plextv.ProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Lightweight calls against a Plex Media Server that are needed before a server is
 * selected (so they cannot go through a Retrofit instance bound to one base URL).
 */
class PmsProbe(
    baseClient: OkHttpClient,
    private val json: Json,
    timeoutMillis: Long = 3_000,
    private val clock: () -> Long = System::currentTimeMillis,
) : ConnectionProber {

    private val client = baseClient.newBuilder()
        .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun probe(connection: CandidateConnection, token: String): ProbeResult {
        val started = clock()
        return try {
            val identity = get<IdentityResponse>(connection.uri, "identity", token)
            ProbeResult(connection, identity.mediaContainer.machineIdentifier, clock() - started)
        } catch (e: Exception) {
            ProbeResult(connection, null, clock() - started, error = e.javaClass.simpleName + ": " + e.message)
        }
    }

    /** Reads the server's friendly name, machine id and version from `{uri}/`. */
    suspend fun serverInfo(uri: String, token: String): ServerRootResponse = get(uri, "", token)

    private suspend inline fun <reified T> get(baseUri: String, path: String, token: String): T =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(baseUri.trimEnd('/') + "/" + path)
                .header(PlexHeadersInterceptor.TOKEN_HEADER, token)
                .build()
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                json.decodeFromString<T>(response.body.string())
            }
        }
}
