package dk.simon.plexhome

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader

class PlexHomeApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PlexLog.i("Plex Home ${BuildConfig.VERSION_NAME} started")
    }

    /** Coil uses the app's OkHttp client, so image requests get the Plex token header. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = container.imageLoader(context)
}

val Context.appContainer: AppContainer
    get() = (applicationContext as PlexHomeApp).container
