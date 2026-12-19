@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package dk.simon.plexhome.data.session

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.store() = SessionStore(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.newFile("session.preferences_pb").also { it.delete() } },
    )

    private val server = ServerConfig("Friends Server", "mid", "https://remote:46637", "srv-token", ConnectionKind.REMOTE)

    @Test
    fun `client identifier is generated once and kept`() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val first = store.clientIdentifier()
        assertEquals(first, store.clientIdentifier())
        assertTrue(first.isNotBlank())
    }

    @Test
    fun `saving a server logs in and survives reads`() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        assertFalse(store.current().isLoggedIn)

        store.saveAccountToken("acct")
        store.saveServer(server)

        val session = store.current()
        assertTrue(session.isLoggedIn)
        assertEquals("acct", session.accountToken)
        assertEquals(server, session.server)
    }

    @Test
    fun `logout clears tokens but keeps client identifier`() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val id = store.clientIdentifier()
        store.saveAccountToken("acct")
        store.saveServer(server)

        store.clear()

        val session = store.current()
        assertNull(session.accountToken)
        assertNull(session.server)
        assertEquals(id, store.clientIdentifier())
    }
}
