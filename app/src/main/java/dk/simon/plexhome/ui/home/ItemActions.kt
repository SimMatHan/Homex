package dk.simon.plexhome.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.focusOnHover
import dk.simon.plexhome.ui.components.ignoreHeldSelectKey
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.theme.Homex
import kotlinx.coroutines.delay

/** One entry in the long-press menu. */
class ItemAction(val label: String, val icon: ImageVector, val run: () -> Unit)

/**
 * Long-press menu for a card: a centred panel over a dark scrim. Focus stays inside until an
 * action is chosen or Back is pressed.
 */
@Composable
fun ItemActionsDialog(item: MediaItem, actions: List<ItemAction>, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(10) {
            delay(16)
            if (first.tryRequestFocus()) return@LaunchedEffect
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(480.dp)
                .background(Homex.Surface, RoundedCornerShape(16.dp))
                .padding(28.dp)
                .ignoreHeldSelectKey()
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup(),
        ) {
            Text(item.title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            listOfNotNull(item.episodeLabel, item.episodeTitle).joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Homex.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                actions.forEachIndexed { index, action ->
                    ActionRow(
                        action,
                        onClick = {
                            onDismiss()
                            action.run()
                        },
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
                ActionRow(ItemAction("Annuller", HxIcons.Close) {}, onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun ActionRow(action: ItemAction, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(52.dp).focusOnHover(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.06f),
            contentColor = Homex.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(action.icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Text(action.label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** A short message at the bottom of the screen that fades away after a few seconds. */
@Composable
fun NoticeToast(message: String?, onShown: () -> Unit, modifier: Modifier = Modifier) {
    // Keep the text while the toast fades out.
    val last = remember { androidx.compose.runtime.mutableStateOf("") }
    if (message != null) last.value = message
    LaunchedEffect(message) {
        if (message != null) {
            delay(3_500)
            onShown()
        }
    }
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        Box(
            Modifier
                .background(Homex.SurfaceRaised, RoundedCornerShape(50))
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Text(last.value, style = MaterialTheme.typography.titleMedium, color = Homex.TextPrimary)
        }
    }
}
