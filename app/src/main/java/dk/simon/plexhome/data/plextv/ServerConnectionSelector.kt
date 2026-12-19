package dk.simon.plexhome.data.plextv

import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.data.session.ConnectionKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** A server the account can use, as advertised by plex.tv/api/v2/resources. */
data class ServerCandidate(
    val name: String,
    val machineIdentifier: String,
    val accessToken: String,
    val owned: Boolean,
    val connections: List<CandidateConnection>,
)

data class CandidateConnection(
    val uri: String,
    val kind: ConnectionKind,
)

/** Result of probing one connection. */
data class ProbeResult(
    val connection: CandidateConnection,
    /** machineIdentifier reported by the server, or null if it did not answer. */
    val machineIdentifier: String?,
    val elapsedMillis: Long,
    val error: String? = null,
)

/** Calls `{uri}/identity` with a short timeout. */
fun interface ConnectionProber {
    suspend fun probe(connection: CandidateConnection, token: String): ProbeResult
}

data class SelectedConnection(
    val connection: CandidateConnection,
    val elapsedMillis: Long,
    val allResults: List<ProbeResult>,
)

/**
 * Picks the best reachable connection: local → remote → relay.
 *
 * All connections are probed in parallel (so an unreachable LAN address does not cost
 * 3 s before remote is tried), and a connection only counts when the server answers with
 * the expected machineIdentifier – a shared server's "local" address can collide with a
 * device on our own LAN.
 */
class ServerConnectionSelector(private val prober: ConnectionProber) {

    suspend fun select(server: ServerCandidate): SelectedConnection? = coroutineScope {
        val ordered = server.connections.sortedBy { it.kind.ordinal }
        val results = ordered
            .map { connection -> async { prober.probe(connection, server.accessToken) } }
            .awaitAll()

        results.forEach {
            PlexLog.d(
                "Probe ${it.connection.kind} ${it.connection.uri}: " +
                    (it.machineIdentifier?.let { id -> "ok id=$id" } ?: "failed ${it.error}") +
                    " in ${it.elapsedMillis} ms",
            )
        }

        results
            .firstOrNull { it.machineIdentifier == server.machineIdentifier }
            ?.let { SelectedConnection(it.connection, it.elapsedMillis, results) }
    }
}
