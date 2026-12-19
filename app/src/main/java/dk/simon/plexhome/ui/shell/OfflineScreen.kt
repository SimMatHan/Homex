package dk.simon.plexhome.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.ui.components.HxButton
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.home.ContentStart
import dk.simon.plexhome.ui.theme.Homex
import kotlinx.coroutines.delay

/** Shown instead of a tab while the Plex server cannot be reached (see ServerHealth). */
@Composable
fun OfflineScreen(serverName: String, checking: Boolean, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50)
        retryFocus.tryRequestFocus()
    }
    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Column(
            Modifier.fillMaxSize().padding(start = ContentStart, end = 120.dp, top = 140.dp),
        ) {
            Text("Kan ikke få forbindelse til $serverName", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(16.dp))
            Text(
                "Serveren svarer ikke lige nu. Måske er den slukket, eller også er tv'et eller serveren " +
                    "røget af nettet. Homex prøver selv igen hvert halve minut og leder også efter en ny adresse.",
                style = MaterialTheme.typography.bodyLarge,
                color = Homex.TextSecondary,
                modifier = Modifier.fillMaxWidth(0.75f),
            )
            Spacer(Modifier.height(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HxButton(
                    if (checking) "Prøver …" else "Prøv igen",
                    onClick = { if (!checking) onRetry() },
                    icon = HxIcons.Restart,
                    primary = true,
                    modifier = Modifier.focusRequester(retryFocus),
                )
                HxButton("Indstillinger", onClick = onOpenSettings, icon = HxIcons.Settings)
            }
        }
    }
}
