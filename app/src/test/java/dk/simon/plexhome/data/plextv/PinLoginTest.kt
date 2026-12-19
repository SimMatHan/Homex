@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package dk.simon.plexhome.data.plextv

import dk.simon.plexhome.data.model.PinDto
import dk.simon.plexhome.data.model.PlexResourceDto
import dk.simon.plexhome.data.model.PlexUserDto
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class PinLoginTest {

    /** Scripted plex.tv: each created PIN gets a list of poll answers. */
    private class FakeApi(private val pins: List<Pair<PinDto, ArrayDeque<() -> PinDto>>>) : PlexTvApi {
        var created = 0
        var polls = 0
        override suspend fun createPin(): PinDto = pins[created++].first
        override suspend fun checkPin(id: Long): PinDto {
            polls++
            val queue = pins.first { it.first.id == id }.second
            return (queue.removeFirstOrNull() ?: { pins.first { it.first.id == id }.first })()
        }
        override suspend fun user(token: String): PlexUserDto = error("unused")
        override suspend fun resources(token: String, includeHttps: Int, includeRelay: Int): List<PlexResourceDto> =
            error("unused")
    }

    private fun pin(id: Long, code: String, expiresIn: Int = 900, token: String? = null) =
        PinDto(id = id, code = code, expiresIn = expiresIn, authToken = token)

    private fun TestScope.login(api: PlexTvApi) = PinLogin(api, pollIntervalMillis = 2_000, clock = { currentTime })

    @Test
    fun `shows code then emits token when linked`() = runTest {
        val api = FakeApi(
            listOf(
                pin(1, "ABCD") to ArrayDeque(
                    listOf({ pin(1, "ABCD") }, { pin(1, "ABCD") }, { pin(1, "ABCD", token = "tok") }),
                ),
            ),
        )

        val events = login(api).run().toList()

        assertEquals(
            listOf(PinLoginEvent.CodeReady("ABCD"), PinLoginEvent.Authorized("tok")),
            events,
        )
        assertEquals(3, api.polls)
        assertEquals("polls every 2 s", 6_000L, currentTime)
    }

    @Test
    fun `creates a new code when the first one expires`() = runTest {
        val api = FakeApi(
            listOf(
                pin(1, "OLD1", expiresIn = 10) to ArrayDeque(),
                pin(2, "NEW2") to ArrayDeque(listOf({ pin(2, "NEW2", token = "tok") })),
            ),
        )

        val events = login(api).run().toList()

        assertEquals(
            listOf(
                PinLoginEvent.CodeReady("OLD1"),
                PinLoginEvent.CodeReady("NEW2"),
                PinLoginEvent.Authorized("tok"),
            ),
            events,
        )
        assertEquals(2, api.created)
    }

    @Test
    fun `404 from plex tv also triggers a new code`() = runTest {
        val notFound = HttpException(Response.error<PinDto>(404, "".toResponseBody()))
        val api = FakeApi(
            listOf(
                pin(1, "GONE") to ArrayDeque(listOf({ throw notFound })),
                pin(2, "NEXT") to ArrayDeque(listOf({ pin(2, "NEXT", token = "tok") })),
            ),
        )

        val events = login(api).run().toList()

        assertEquals(PinLoginEvent.CodeReady("NEXT"), events[1])
        assertEquals(PinLoginEvent.Authorized("tok"), events.last())
    }

    @Test
    fun `network errors while polling are retried`() = runTest {
        val api = FakeApi(
            listOf(
                pin(1, "ABCD") to ArrayDeque(
                    listOf({ throw IOException("offline") }, { pin(1, "ABCD", token = "tok") }),
                ),
            ),
        )

        val events = login(api).run().toList()

        assertEquals(PinLoginEvent.Authorized("tok"), events.last())
        assertEquals(1, api.created)
    }
}
