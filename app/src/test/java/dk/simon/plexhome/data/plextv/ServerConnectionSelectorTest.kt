@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package dk.simon.plexhome.data.plextv

import dk.simon.plexhome.data.session.ConnectionKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerConnectionSelectorTest {

    private val id = "server-id"
    private val local = CandidateConnection("https://local:32400", ConnectionKind.LOCAL)
    private val remote = CandidateConnection("https://remote:46637", ConnectionKind.REMOTE)
    private val relay = CandidateConnection("https://relay:8443", ConnectionKind.RELAY)

    private fun server(vararg connections: CandidateConnection) =
        ServerCandidate("Server", id, "token", owned = false, connections = connections.toList())

    /** Answers per URI: machine id (or null for failure) and how long it takes. */
    private fun prober(answers: Map<String, Pair<String?, Long>>) = ConnectionProber { connection, _ ->
        val (machineId, millis) = answers.getValue(connection.uri)
        delay(millis)
        ProbeResult(connection, machineId, millis, error = if (machineId == null) "timeout" else null)
    }

    @Test
    fun `prefers local over remote and relay when all answer`() = runTest {
        val selector = ServerConnectionSelector(
            prober(mapOf(local.uri to (id to 50L), remote.uri to (id to 20L), relay.uri to (id to 10L))),
        )
        assertEquals(local, selector.select(server(relay, remote, local))?.connection)
    }

    @Test
    fun `falls back to remote when local is unreachable, probing in parallel`() = runTest {
        val selector = ServerConnectionSelector(
            prober(mapOf(local.uri to (null to 3_000L), remote.uri to (id to 40L), relay.uri to (id to 1_500L))),
        )

        val selected = selector.select(server(local, remote, relay))

        assertEquals(remote, selected?.connection)
        assertEquals(3, selected?.allResults?.size)
        assertEquals("all probes run at once, not 3 s + 40 ms + 1.5 s", 3_000L, currentTime)
    }

    @Test
    fun `ignores a connection that answers with another machine identifier`() = runTest {
        // A shared server's LAN address can hit a different Plex server on our own network.
        val selector = ServerConnectionSelector(
            prober(mapOf(local.uri to ("someone-else" to 5L), remote.uri to (id to 40L))),
        )
        assertEquals(remote, selector.select(server(local, remote))?.connection)
    }

    @Test
    fun `returns null when nothing answers`() = runTest {
        val selector = ServerConnectionSelector(
            prober(mapOf(local.uri to (null to 3_000L), relay.uri to (null to 3_000L))),
        )
        assertNull(selector.select(server(local, relay)))
    }
}
