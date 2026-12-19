package dk.simon.plexhome.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * The app's main frame: the selected tab's page with the side menu on top.
 * Tabs keep their own state (ViewModels are keyed per tab by the caller).
 */
@Composable
fun MainScaffold(
    content: @Composable (MainTab, selectTab: (MainTab) -> Unit) -> Unit,
) {
    var tab by rememberSaveable { mutableTabState() }
    Box(Modifier.fillMaxSize()) {
        content(tab) { tab = it }
        NavRail(selected = tab, onSelect = { tab = it })
    }
}

private fun mutableTabState() = androidx.compose.runtime.mutableStateOf(MainTab.HOME)
