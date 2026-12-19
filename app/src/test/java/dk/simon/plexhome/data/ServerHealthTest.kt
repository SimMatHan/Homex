package dk.simon.plexhome.data

import dk.simon.plexhome.data.plextv.CandidateConnection
import dk.simon.plexhome.data.plextv.SelectedConnection
import dk.simon.plexhome.data.plextv.ServerCandidate
import dk.simon.plexhome.data.session.ConnectionKind
import dk.simon.plexhome.data.session.ServerConfig
import dk.simon.plexhome.data.session.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ServerHealthTest {

    private val oldServer = ServerConfig("Vens server", "machine-1", "https://1-2-3-4.abc.plex.direct:32400", "server-token", ConnectionKind.REMOTE)

    private inner class Fixture(scope: CoroutineScope, accountToken: String? = "account-token") {
        var session: Session? = Session(accountToken, oldServer)
        var probeOk = false
        var account = AccountCheck.VALID
        var candidates: () -> List<ServerCandidate> = { listOf(candidate("https://5-6-7-8.abc.plex.direct:32400")) }
        var reachable = true
        var logoutMessage: String? = null
        var probes = 0

        val health = ServerHealth(
            scope = scope,
            session = { session },
            probe = { probes++; probeOk },
            checkAccount = { account },
            servers = { candidates() },
            select = { c -> if (reachable) SelectedConnection(c.connections.first(), 50, emptyList()) else null },
            saveServer = { server -> session = session?.copy(server = server) },
            logout = { message -> logoutMessage = message; session = Session() },
            clock = { 0L },
            retryDelayMillis = 30_000,
        )

        fun candidate(uri: String, token: String = "server-token") =
            ServerCandidate("Vens server", "machine-1", token, owned = false, listOf(CandidateConnection(uri, ConnectionKind.REMOTE)))
    }

    private fun TestScope.fixture(accountToken: String? = "account-token") = Fixture(backgroundScope, accountToken)

    @Test
    fun `a transient failure with a live server changes nothing`() = runTest {
        val f = fixture().apply { probeOk = true }
        f.health.onNetworkFailure()
        runCurrent()
        assertEquals(ServerStatus.OK, f.health.status.value)
        assertEquals(oldServer, f.session?.server)
        assertEquals(0, f.health.generation.value)
    }

    @Test
    fun `a dead address is replaced by a new one from plex_tv`() = runTest {
        val f = fixture()
        f.health.onNetworkFailure()
        runCurrent()
        assertEquals("https://5-6-7-8.abc.plex.direct:32400", f.session?.server?.uri)
        assertEquals(ServerStatus.OK, f.health.status.value)
        assertEquals(1, f.health.generation.value)
    }

    @Test
    fun `unreachable server is retried until it answers again`() = runTest {
        val f = fixture().apply { reachable = false }
        f.health.onNetworkFailure()
        runCurrent()
        assertEquals(ServerStatus.UNREACHABLE, f.health.status.value)

        f.probeOk = true
        advanceTimeBy(30_001)
        runCurrent()
        assertEquals(ServerStatus.OK, f.health.status.value)
        assertEquals(1, f.health.generation.value)
    }

    @Test
    fun `plex_tv being offline too means unreachable, not logged out`() = runTest {
        val f = fixture().apply { candidates = { throw IOException("no network") } }
        f.health.onNetworkFailure()
        runCurrent()
        assertEquals(ServerStatus.UNREACHABLE, f.health.status.value)
        assertNull(f.logoutMessage)
    }

    @Test
    fun `any server answer ends the unreachable state`() = runTest {
        val f = fixture().apply { reachable = false }
        f.health.onNetworkFailure()
        runCurrent()
        f.health.onServerResponse()
        assertEquals(ServerStatus.OK, f.health.status.value)
    }

    @Test
    fun `expired account token logs out with an explanation`() = runTest {
        val f = fixture().apply { account = AccountCheck.EXPIRED }
        f.health.onUnauthorized()
        runCurrent()
        assertTrue(f.logoutMessage!!.contains("udløbet"))
    }

    @Test
    fun `valid account gets a fresh server token, a second 401 right after logs out`() = runTest {
        val f = fixture().apply { candidates = { listOf(candidate(oldServer.uri, token = "new-token")) } }
        f.health.onUnauthorized()
        runCurrent()
        assertEquals("new-token", f.session?.server?.accessToken)
        assertNull(f.logoutMessage)

        f.health.onUnauthorized()
        runCurrent()
        assertTrue(f.logoutMessage != null)
    }

    @Test
    fun `manual setup without account token logs out on 401`() = runTest {
        val f = fixture(accountToken = null)
        f.health.onUnauthorized()
        runCurrent()
        assertTrue(f.logoutMessage != null)
    }

    @Test
    fun `a server that is no longer shared logs out`() = runTest {
        val f = fixture().apply { candidates = { emptyList() } }
        f.health.onNetworkFailure()
        runCurrent()
        assertTrue(f.logoutMessage!!.contains("ikke længere delt"))
    }

    @Test
    fun `nothing happens while logged out`() = runTest {
        val f = fixture().apply { session = Session() }
        f.health.onNetworkFailure()
        f.health.onUnauthorized()
        runCurrent()
        assertEquals(0, f.probes)
        assertNull(f.logoutMessage)
    }

    @Test
    fun `tokens only go to their own hosts`() {
        val session = Session("account-token", oldServer)
        assertEquals("account-token", sessionTokenFor("https://plex.tv/api/v2/user".toHttpUrl(), session))
        assertEquals("account-token", sessionTokenFor("https://metadata.provider.plex.tv/library/x".toHttpUrl(), session))
        assertEquals("server-token", sessionTokenFor("https://1-2-3-4.abc.plex.direct:32400/library/sections".toHttpUrl(), session))
        assertNull(sessionTokenFor("https://www.netflix.com/tudum/top10/data/all-weeks-countries.tsv".toHttpUrl(), session))
        assertNull(sessionTokenFor("https://1-2-3-4.abc.plex.direct:443/".toHttpUrl(), session))
        assertNull(sessionTokenFor("https://evilplex.tv/".toHttpUrl(), session))
    }
}
