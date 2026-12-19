package dk.simon.plexhome.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import dk.simon.plexhome.ui.components.tryRequestFocus
import kotlinx.coroutines.delay

/**
 * The app's main frame: the selected tab's page with the side menu on top.
 * Tabs keep their own state (ViewModels are keyed per tab by the caller).
 *
 * Back (streaming-app style): a page may first undo its own state (search text, filters – those
 * handlers are registered later and win); then Back moves focus to the menu, then to "Hjem",
 * and only Back on the "Hjem" menu item leaves the app.
 */
@Composable
fun MainScaffold(
    content: @Composable (MainTab, selectTab: (MainTab) -> Unit) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var railFocused by remember { mutableStateOf(false) }
    val railRequester = remember { FocusRequester() }
    var focusRail by remember { mutableStateOf(0) }

    LaunchedEffect(focusRail) {
        if (focusRail == 0) return@LaunchedEffect
        repeat(10) {
            delay(16)
            if (railRequester.tryRequestFocus()) return@LaunchedEffect
        }
    }

    BackHandler(enabled = tab != MainTab.HOME || !railFocused) {
        if (railFocused) tab = MainTab.HOME
        focusRail++
    }

    // The page is one focus group that remembers its last focused element, so Right from the
    // menu returns to where you were (or the page's first element) instead of relying on
    // geometric focus search under the overlaying menu.
    val contentRequester = remember { FocusRequester() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(contentRequester)
                .focusRestorer()
                .focusGroup(),
        ) {
            content(tab) { tab = it }
        }
        NavRail(
            selected = tab,
            onSelect = { tab = it },
            selectedRequester = railRequester,
            onFocusedChange = { railFocused = it },
            contentRequester = contentRequester,
        )
    }
}
