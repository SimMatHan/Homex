package dk.simon.plexhome

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dk.simon.plexhome.ui.AppNavigation
import dk.simon.plexhome.ui.theme.HomexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer
        container.handleIntentUri(intent?.data)
        setContent {
            HomexTheme {
                AppNavigation(container)
            }
        }
    }

    /** singleTask: a Watch Next card tapped while the app runs arrives here. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        appContainer.handleIntentUri(intent.data)
    }
}
