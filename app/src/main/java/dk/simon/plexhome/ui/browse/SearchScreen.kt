package dk.simon.plexhome.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.data.pms.ImageUrls
import dk.simon.plexhome.data.pms.PmsApi
import dk.simon.plexhome.data.pms.toMediaItem
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.ui.components.HxIcons
import dk.simon.plexhome.ui.components.PosterCard
import dk.simon.plexhome.ui.components.RowBleed
import dk.simon.plexhome.ui.components.bleedStart
import dk.simon.plexhome.ui.components.tryRequestFocus
import dk.simon.plexhome.ui.home.ContentStart
import dk.simon.plexhome.ui.theme.Homex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class SearchUiState(val query: String = "", val searching: Boolean = false, val results: List<MediaItem> = emptyList())

/** Searches the server (hubs/search, verified) for movies and shows as you type. */
class SearchViewModel(private val api: () -> PmsApi) : ViewModel() {
    val query = TextFieldState()
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    init {
        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            snapshotFlow { query.text.toString().trim() }
                .debounce(400)
                .distinctUntilChanged()
                .collect { q -> search(q) }
        }
    }

    private suspend fun search(q: String) {
        if (q.length < 2) {
            _state.value = SearchUiState(query = q)
            return
        }
        _state.value = _state.value.copy(query = q, searching = true)
        val results = try {
            api().search(q, limit = 30).mediaContainer.hubs
                .filter { it.type == "movie" || it.type == "show" }
                .flatMap { it.metadata }
                .map { it.toMediaItem() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        _state.value = SearchUiState(query = q, searching = false, results = results)
    }
}

@Composable
fun SearchScreen(viewModel: SearchViewModel, imageUrls: ImageUrls, onOpenItem: (MediaItem) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { fieldFocus.tryRequestFocus() }
    // Back undoes the search before it leaves the page.
    BackHandler(enabled = viewModel.query.text.isNotEmpty()) {
        viewModel.query.edit { replace(0, length, "") }
        fieldFocus.tryRequestFocus()
    }

    Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
        Column(Modifier.fillMaxSize().padding(start = ContentStart, top = 48.dp, end = 64.dp)) {
            Text("Søg", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(20.dp))
            SearchField(viewModel.query, Modifier.focusRequester(fieldFocus))
            Spacer(Modifier.height(24.dp))
            when {
                state.query.length < 2 -> Text(
                    "Skriv mindst to bogstaver – fx en titel, en skuespiller eller en instruktør.",
                    color = Homex.TextTertiary,
                    style = MaterialTheme.typography.bodyLarge,
                )
                state.searching && state.results.isEmpty() -> Text("Søger …", color = Homex.TextTertiary)
                state.results.isEmpty() -> Text("Intet fundet for \"${state.query}\".", color = Homex.TextTertiary)
                else -> LazyVerticalGrid(
                    modifier = Modifier.bleedStart(),
                    columns = GridCells.Adaptive(124.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp, start = RowBleed + 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    items(state.results, key = { it.ratingKey }) { item ->
                        PosterCard(item, imageUrls.poster(item.posterPath), { onOpenItem(item) }, {})
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(state: TextFieldState, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth(0.6f)
            .background(Homex.SurfaceRaised, shape)
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Homex.Focus else Homex.Outline), shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(HxIcons.Search, contentDescription = null, tint = Homex.TextSecondary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        BasicTextField(
            state = state,
            interactionSource = interaction,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.titleLarge.copy(color = Homex.TextPrimary),
            cursorBrush = SolidColor(Homex.Violet),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
