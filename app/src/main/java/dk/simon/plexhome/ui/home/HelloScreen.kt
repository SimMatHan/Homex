package dk.simon.plexhome.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.PlexLog
import dk.simon.plexhome.R
import dk.simon.plexhome.ui.theme.PlexHomeTheme

/** Phase 0 placeholder screen used to verify that the app launches and D-pad focus works. */
@Composable
fun HelloScreen() {
    var clicks by rememberSaveable { mutableIntStateOf(0) }
    val primaryFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { primaryFocus.requestFocus() }

    Surface(modifier = Modifier.fillMaxSize(), shape = RectangleShape) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.hello_title),
                style = MaterialTheme.typography.displayMedium,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.hello_subtitle),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Button(
                    onClick = {
                        clicks++
                        PlexLog.d("Primary button clicked ($clicks)")
                    },
                    modifier = Modifier.focusRequester(primaryFocus),
                ) {
                    Text(stringResource(R.string.hello_button_primary))
                }
                Button(
                    onClick = {
                        clicks++
                        PlexLog.d("Secondary button clicked ($clicks)")
                    },
                ) {
                    Text(stringResource(R.string.hello_button_secondary))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.hello_click_count, clicks),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun HelloScreenPreview() {
    PlexHomeTheme { HelloScreen() }
}
