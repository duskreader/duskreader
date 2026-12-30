package eu.kanade.presentation.manga.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.util.formattedMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import mihon.domain.pornhwadb.interactor.GalleryTitles
import mihon.domain.pornhwadb.model.SeriesSearchResult
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha
import kotlin.time.Duration.Companion.milliseconds

private val TYPING_PAUSE = 400.milliseconds

@Composable
fun SeriesSearchDialog(
    initialQuery: String,
    galleryTitles: GalleryTitles,
    search: suspend (String) -> List<SeriesSearchResult>,
    onSelect: (SeriesSearchResult) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val query = rememberTextFieldState(initialQuery)
    var results by remember { mutableStateOf<List<SeriesSearchResult>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        snapshotFlow { query.text.trim().toString() }
            .distinctUntilChanged()
            .collectLatest { text ->
                results = null
                error = null
                if (text.isEmpty()) {
                    results = emptyList()
                    return@collectLatest
                }
                delay(TYPING_PAUSE)
                try {
                    results = search(text)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = with(context) { e.formattedMessage }
                }
            }
    }

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(modifier = Modifier.padding(vertical = 24.dp)) {
            Text(
                text = stringResource(MR.strings.series_find),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            OutlinedTextField(
                state = query,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            )
            val found = results
            val message = error
            when {
                message != null -> Text(text = message, modifier = Modifier.padding(horizontal = 24.dp))
                found == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                found.isEmpty() -> Text(
                    text = stringResource(MR.strings.no_results_found),
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                else -> LazyColumn(modifier = Modifier.heightIn(max = 480.dp)) {
                    items(items = found, key = { it.id }) {
                        SeriesSearchItem(
                            result = it,
                            hasGallery = it.title in galleryTitles,
                            onClick = { onSelect(it) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesSearchItem(
    result: SeriesSearchResult,
    hasGallery: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MangaCover.Book(data = result.coverUrl, modifier = Modifier.width(56.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = result.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (result.creators.isNotEmpty()) {
                Text(
                    text = result.creators.joinToString(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.secondaryItemAlpha(),
                )
            }
            if (hasGallery) {
                Text(
                    text = stringResource(MR.strings.series_has_gallery),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
