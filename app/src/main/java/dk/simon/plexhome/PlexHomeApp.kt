package dk.simon.plexhome

import android.app.Application
import android.content.Context

class PlexHomeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PlexLog.i("Plex Home ${BuildConfig.VERSION_NAME} started")
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as PlexHomeApp).container
