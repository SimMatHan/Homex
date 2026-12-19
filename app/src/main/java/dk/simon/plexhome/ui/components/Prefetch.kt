package dk.simon.plexhome.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.size.Size

/**
 * Loads artwork before it scrolls into view, so the next row's posters are already in memory
 * when the D-pad gets there (over a remote connection each poster is a ~100–300 ms round trip).
 *
 * Images are requested at their original (server-transcoded) size: Coil then reuses the cached
 * bitmap for any smaller display size, so the card shows it without another decode.
 */
class ImagePrefetcher(private val context: Context) {
    private val loader = SingletonImageLoader.get(context)
    private val requested = object : LinkedHashMap<String, Unit>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>?) = size > 600
    }

    fun prefetch(urls: Iterable<String?>) {
        for (url in urls) {
            if (url == null || requested.put(url, Unit) != null) continue
            loader.enqueue(ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).build())
        }
    }
}

@Composable
fun rememberImagePrefetcher(): ImagePrefetcher {
    val context = LocalContext.current
    return remember(context) { ImagePrefetcher(context.applicationContext) }
}
