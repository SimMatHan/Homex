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
    fun landscape(path: String?) = transcode(path, LANDSCAPE_WIDTH, LANDSCAPE_HEIGHT)
    fun backdrop(path: String?) = transcode(path, BACKDROP_WIDTH, BACKDROP_HEIGHT)

    companion object {
        // Pixel sizes for a 1080p screen at 2.0 density (cards are 116 dp / 200 dp wide).
        const val POSTER_WIDTH = 232
        const val POSTER_HEIGHT = 348
        const val LANDSCAPE_WIDTH = 400
        const val LANDSCAPE_HEIGHT = 225
        const val BACKDROP_WIDTH = 1280
        const val BACKDROP_HEIGHT = 720
    }
}
