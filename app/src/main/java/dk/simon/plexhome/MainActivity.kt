package dk.simon.plexhome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dk.simon.plexhome.ui.AppNavigation
import dk.simon.plexhome.ui.theme.PlexHomeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer
        setContent {
            PlexHomeTheme {
                AppNavigation(container)
            }
        }
    }
}
