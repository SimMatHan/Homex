package dk.simon.plexhome.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.theme.Homex

enum class MainTab(val label: String, val icon: ImageVector) {
    SEARCH("Søg", HxIcons.Search),
    HOME("Hjem", HxIcons.Home),
    MOVIES("Film", HxIcons.Movie),
    SHOWS("Serier", HxIcons.Tv),
    GUIDE("TV-guide", HxIcons.Live),
    SETTINGS("Indstillinger", HxIcons.Settings),
}

val RailCollapsedWidth = 80.dp
private val RailExpandedWidth = 250.dp

/**
 * Netflix-style side menu: icons only until it gets focus, then it widens with labels over a dark
 * scrim. It overlays the content instead of pushing it, so rows are never re-laid out (cheap on
 * the Chromecast).
 */
@Composable
fun NavRail(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    selectedRequester: FocusRequester = remember { FocusRequester() },
    onFocusedChange: (Boolean) -> Unit = {},
    /** Right from the menu goes here (the page, which restores its last focused element). */
    contentRequester: FocusRequester? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (expanded) RailExpandedWidth else RailCollapsedWidth, tween(180), label = "rail")
    // Entering the menu always lands on the current tab (not on whichever item is nearest).
    LaunchedEffect(expanded) { if (expanded) selectedRequester.tryRequestFocus() }

    Box(
        modifier
            .fillMaxHeight()
            .width(width)
            .background(
                if (expanded) {
                    Brush.horizontalGradient(listOf(Homex.Background, Homex.Background.copy(alpha = 0.92f), Color.Transparent))
                } else {
                    Brush.horizontalGradient(listOf(Homex.Background.copy(alpha = 0.85f), Color.Transparent))
                },
            )
            .onFocusChanged {
                expanded = it.hasFocus
                onFocusedChange(it.hasFocus)
            },
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .padding(horizontal = 14.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Wordmark(expanded)
            Spacer(Modifier.height(40.dp))
            // Up/Down are wired explicitly: the expanded menu overlays the content, so plain focus
            // search would jump from "Serier" into a card instead of down to "Indstillinger".
            val tabs = MainTab.entries
            val itemRequesters = remember { tabs.associateWith { FocusRequester() } }
            tabs.forEachIndexed { index, tab ->
                if (tab == MainTab.SETTINGS) Spacer(Modifier.weight(1f))
                RailItem(
                    tab = tab,
                    selected = tab == selected,
                    expanded = expanded,
                    onClick = { onSelect(tab) },
                    modifier = Modifier
                        .focusRequester(itemRequesters.getValue(tab))
                        .then(if (tab == selected) Modifier.focusRequester(selectedRequester) else Modifier)
                        .focusProperties {
                            up = tabs.getOrNull(index - 1)?.let(itemRequesters::getValue) ?: FocusRequester.Cancel
                            down = tabs.getOrNull(index + 1)?.let(itemRequesters::getValue) ?: FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            contentRequester?.let { right = it }
                        },
                )
            }
        }
    }
}

@Composable
private fun Wordmark(expanded: Boolean) {
    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Homex.BrandGradient),
            contentAlignment = Alignment.Center,
        ) {
            Text("H", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
        AnimatedVisibility(expanded, enter = fadeIn(), exit = fadeOut()) {
            Text(
                "Homex",
                modifier = Modifier.padding(start = 12.dp),
                color = Homex.TextPrimary,
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                letterSpacing = (-0.5).sp,
            )
        }
    }
}

@Composable
private fun RailItem(
    tab: MainTab,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(48.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (selected) Homex.TextPrimary else Homex.TextTertiary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Row(Modifier.fillMaxHeight().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(24.dp))
            if (expanded) {
                Spacer(Modifier.width(16.dp))
                Text(tab.label, style = MaterialTheme.typography.titleMedium)
            }
        }
        // Selected tab marker while collapsed.
        if (selected && !expanded) {
            Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                Box(
                    Modifier
                        .padding(start = 14.dp, bottom = 4.dp)
                        .width(24.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Homex.BrandGradient),
                )
            }
        }
    }
}
