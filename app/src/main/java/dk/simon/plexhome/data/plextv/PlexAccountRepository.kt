package dk.simon.plexhome.data.plextv

import dk.simon.plexhome.data.model.PlexResourceDto
import dk.simon.plexhome.data.model.PlexUserDto
import dk.simon.plexhome.data.session.ConnectionKind

/** plex.tv account operations: token validation and server discovery. */
class PlexAccountRepository(private val api: PlexTvApi) {

    suspend fun validateToken(token: String): PlexUserDto = api.user(token)

    /** Servers the account can use, with the token each one expects. */
    suspend fun servers(accountToken: String): List<ServerCandidate> =
        api.resources(accountToken).toServerCandidates(accountToken)
}

internal fun List<PlexResourceDto>.toServerCandidates(accountToken: String): List<ServerCandidate> =
    filter { it.isServer }
        .map { resource ->
            ServerCandidate(
                name = resource.name,
                machineIdentifier = resource.clientIdentifier,
                accessToken = resource.accessToken ?: accountToken,
                owned = resource.owned,
                connections = resource.connections.map { c ->
                    CandidateConnection(
                        uri = c.uri,
                        kind = when {
                            c.relay -> ConnectionKind.RELAY
                            c.local -> ConnectionKind.LOCAL
                            else -> ConnectionKind.REMOTE
                        },
                    )
                },
            )
        }
        // Owned servers first, then by name.
        .sortedWith(compareBy({ !it.owned }, { it.name.lowercase() }))
