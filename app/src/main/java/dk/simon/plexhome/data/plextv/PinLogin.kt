package dk.simon.plexhome.data.plextv

import dk.simon.plexhome.PlexLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import retrofit2.HttpException
import java.io.IOException

sealed interface PinLoginEvent {
    /** A (new) code is ready to show on screen. */
    data class CodeReady(val code: String) : PinLoginEvent

    /** The user linked the code on plex.tv/link. */
    data class Authorized(val authToken: String) : PinLoginEvent
}

/**
 * plex.tv/link login: create a short PIN, poll it until it carries an auth token,
 * and transparently create a new PIN whenever the current one expires.
 */
class PinLogin(
    private val api: PlexTvApi,
    private val pollIntervalMillis: Long = 2_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun run(): Flow<PinLoginEvent> = flow {
        while (true) {
            val pin = api.createPin()
            PlexLog.i("Created link PIN id=${pin.id}, expires in ${pin.expiresIn}s")
            emit(PinLoginEvent.CodeReady(pin.code))

            val deadline = clock() + (pin.expiresIn ?: DEFAULT_EXPIRY_SECONDS) * 1_000L
            while (clock() < deadline) {
                delay(pollIntervalMillis)
                val checked = try {
                    api.checkPin(pin.id)
                } catch (e: HttpException) {
                    if (e.code() == 404) break // PIN gone/expired on the server side
                    throw e
                } catch (e: IOException) {
                    PlexLog.w("PIN poll failed, retrying: ${e.message}")
                    continue
                }
                val token = checked.authToken
                if (!token.isNullOrEmpty()) {
                    PlexLog.i("PIN ${pin.id} linked")
                    emit(PinLoginEvent.Authorized(token))
                    return@flow
                }
            }
            PlexLog.i("PIN ${pin.id} expired, creating a new one")
        }
    }

    private companion object {
        const val DEFAULT_EXPIRY_SECONDS = 900
    }
}
