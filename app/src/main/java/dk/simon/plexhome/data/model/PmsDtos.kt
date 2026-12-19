package dk.simon.plexhome.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** GET {server}/identity – see fixtures/pms_identity.json. */
@Serializable
data class IdentityResponse(
    @SerialName("MediaContainer") val mediaContainer: IdentityContainer,
)

/** GET {server}/ – see fixtures/pms_root.json. Only the fields we use are modelled. */
@Serializable
data class ServerRootResponse(
    @SerialName("MediaContainer") val mediaContainer: ServerRootContainer,
)

@Serializable
data class ServerRootContainer(
    val friendlyName: String,
    val machineIdentifier: String,
    val version: String? = null,
    val platform: String? = null,
)

@Serializable
data class IdentityContainer(
    val machineIdentifier: String,
    val version: String? = null,
    val claimed: Boolean? = null,
)
