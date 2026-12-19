package dk.simon.plexhome.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** POST/GET https://plex.tv/api/v2/pins – see fixtures/plextv_pin_*.json. */
@Serializable
data class PinDto(
    val id: Long,
    val code: String,
    val expiresIn: Int? = null,
    val expiresAt: String? = null,
    val authToken: String? = null,
)

/** GET https://plex.tv/api/v2/user – see fixtures/plextv_user.json. */
@Serializable
data class PlexUserDto(
    val id: Long,
    val uuid: String,
    val username: String? = null,
    val title: String? = null,
    val friendlyName: String? = null,
    val thumb: String? = null,
)

/** One entry of GET https://plex.tv/api/v2/resources – see fixtures/plextv_resources.json. */
@Serializable
data class PlexResourceDto(
    val name: String,
    val product: String? = null,
    /** Comma separated, e.g. "server" or "client,player". */
    val provides: String = "",
    val clientIdentifier: String,
    val accessToken: String? = null,
    val owned: Boolean = false,
    val presence: Boolean = false,
    val connections: List<PlexConnectionDto> = emptyList(),
) {
    val isServer: Boolean get() = provides.split(',').any { it.trim() == "server" }
}

@Serializable
data class PlexConnectionDto(
    val protocol: String? = null,
    val address: String? = null,
    val port: Int? = null,
    val uri: String,
    val local: Boolean = false,
    val relay: Boolean = false,
    @SerialName("IPv6") val ipv6: Boolean = false,
)
