package dk.simon.plexhome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dk.simon.plexhome.ui.home.HelloScreen
import dk.simon.plexhome.ui.theme.PlexHomeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlexLog.i("MainActivity created (version ${BuildConfig.VERSION_NAME})")
        setContent {
            PlexHomeTheme {
                HelloScreen()
            }
        }
    }
}
