package dk.simon.plexhome.data.pms

import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Builds resized image URLs through the server's photo transcoder, so we never download
 * full-size artwork (a 2000×3000 poster is ~900 KB; a 280×420 one ~25 KB).
 *
 * The token is not put in the URL: image requests go through the app's OkHttp client,
 * whose interceptor adds X-Plex-Token as a header. That keeps tokens out of caches and logs.
 */
class ImageUrls(private val serverUri: String) {

    fun transcode(path: String?, width: Int, height: Int): String? {
        if (path.isNullOrBlank()) return null
        return serverUri.trimEnd('/').toHttpUrl().newBuilder()
            .addPathSegments("photo/:/transcode")
            .addQueryParameter("width", width.toString())
            .addQueryParameter("height", height.toString())
            .addQueryParameter("minSize", "1")
            .addQueryParameter("upscale", "1")
            .addQueryParameter("url", path)
            .build()
            .toString()
    }

    fun poster(path: String?) = transcode(path, POSTER_WIDTH, POSTER_HEIGHT)

    /**
     * For other apps (Google TV's launcher shows Watch Next posters itself and cannot send our
     * headers), the token has to be in the URL. Only used for Watch Next.
     */
    fun externalPoster(path: String?, token: String, landscape: Boolean): String? =
        (if (landscape) landscape(path) else poster(path))
            ?.toHttpUrl()?.newBuilder()?.addQueryParameter("X-Plex-Token", token)?.build()?.toString()
    fun landscape(path: String?) = transcode(path, LANDSCAPE_WIDTH, LANDSCAPE_HEIGHT)
    fun backdrop(path: String?) = transcode(path, BACKDROP_WIDTH, BACKDROP_HEIGHT)
    /** Wide "Udvalgt til dig" cards (300 dp). */
    fun spotlight(path: String?) = transcode(path, SPOTLIGHT_WIDTH, SPOTLIGHT_HEIGHT)

    /** Title logos keep their transparency (the transcoder returns PNG with alpha – verified). */
    fun logo(path: String?) = transcode(path, LOGO_WIDTH, LOGO_HEIGHT)

    companion object {
        // Pixel sizes for a 1080p screen at 2.0 density (cards are 100 dp / 172 dp wide).
        const val POSTER_WIDTH = 200
        const val POSTER_HEIGHT = 300
        const val LANDSCAPE_WIDTH = 344
        const val LANDSCAPE_HEIGHT = 194
        const val SPOTLIGHT_WIDTH = 600
        const val SPOTLIGHT_HEIGHT = 338
        const val BACKDROP_WIDTH = 960
        const val BACKDROP_HEIGHT = 540
        const val LOGO_WIDTH = 640
        const val LOGO_HEIGHT = 240
    }
}
