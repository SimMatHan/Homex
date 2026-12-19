package dk.simon.plexhome.data

import okhttp3.HttpUrl
import dk.simon.plexhome.data.session.Session
import okhttp3.Interceptor
import okhttp3.Response

/** Static description of this client, sent to Plex on every request. */
data class PlexClientInfo(
    val clientIdentifier: String,
    val product: String,
    val version: String,
    val platform: String,
    val device: String,
)

/** Decides which token (if any) a request should carry, based on its URL. */
fun interface PlexTokenProvider {
    fun tokenFor(url: HttpUrl): String?
}

/**
 * Adds the common X-Plex-* headers to every call. An explicit X-Plex-Token header or
 * query parameter on the request wins over the provider, so callers can override it.
 */
class PlexHeadersInterceptor(
    private val clientInfo: () -> PlexClientInfo,
    private val tokenProvider: PlexTokenProvider,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val info = clientInfo()
        val builder = request.newBuilder()
            .header("Accept", "application/json")
            .header("X-Plex-Product", info.product)
            .header("X-Plex-Version", info.version)
            .header("X-Plex-Client-Identifier", info.clientIdentifier)
            .header("X-Plex-Platform", info.platform)
            .header("X-Plex-Device", info.device)

        val hasExplicitToken = request.header(TOKEN_HEADER) != null ||
            request.url.queryParameter(TOKEN_HEADER) != null
        if (!hasExplicitToken) {
            tokenProvider.tokenFor(request.url)?.let { builder.header(TOKEN_HEADER, it) }
        }
        return chain.proceed(builder.build())
    }

    companion object {
        const val TOKEN_HEADER = "X-Plex-Token"
    }
}

/**
 * The account token only goes to plex.tv, the server token only to the selected server.
 * Everything else (netflix.com, …) gets no token at all.
 */
fun sessionTokenFor(url: HttpUrl, session: Session?): String? {
    val current = session ?: return null
    return when {
        url.host == "plex.tv" || url.host.endsWith(".plex.tv") -> current.accountToken
        isSameOrigin(url, current.server?.uri) -> current.server?.accessToken
        else -> null
    }
}
