package dk.simon.plexhome.data.session

/** How the app reaches the selected Plex Media Server. Ordered by preference. */
enum class ConnectionKind { LOCAL, REMOTE, RELAY, MANUAL }

data class ServerConfig(
    val name: String,
    val machineIdentifier: String,
    val uri: String,
    /** Token to use against this server (the server's own accessToken for shared servers). */
    val accessToken: String,
    val connectionKind: ConnectionKind,
)

data class Session(
    /** plex.tv account token. Null when set up manually or logged out. */
    val accountToken: String? = null,
    val server: ServerConfig? = null,
) {
    val isLoggedIn: Boolean get() = server != null

    companion object {
        val Empty = Session()
    }
}
