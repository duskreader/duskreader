package eu.kanade.presentation.manga.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.util.seriesErrorMessage
import eu.kanade.tachiyomi.ui.manga.SimilarSeriesViewModel
import mihon.domain.pornhwadb.model.SimilarSeries
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

@Immutable
data class SimilarSeriesUi(
    val state: SimilarSeriesViewModel.State,
    val onLoad: (seriesId: Long) -> Unit,
    val onRetry: () -> Unit,
    val onOpen: (SimilarSeriesViewModel.Item) -> Unit,
)

fun LazyListScope.similarSeries(similar: SimilarSeriesUi) {
    when (val state = similar.state) {
        SimilarSeriesViewModel.State.Loading -> item(key = "similar-status") {
            Status { CircularProgressIndicator() }
        }
        is SimilarSeriesViewModel.State.Failed -> item(key = "similar-status") {
            Status {
                Text(
                    text = with(LocalContext.current) { state.error.seriesErrorMessage },
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = similar.onRetry) { Text(text = stringResource(MR.strings.action_retry)) }
            }
        }
        is SimilarSeriesViewModel.State.Loaded -> {
            if (state.items.isEmpty()) {
                item(key = "similar-status") {
                    Status { Text(text = stringResource(MR.strings.series_similar_empty)) }
                }
            }
            items(items = state.items, key = { "similar-${it.similar.series.id}" }) {
                SeriesRow(
                    series = it.similar.series,
                    notes = listOfNotNull(
                        getReason(it.similar),
                        stringResource(MR.strings.in_library).takeIf { _ -> it.mangaId != null },
                    ),
                    onClick = { similar.onOpen(it) },
                    horizontalPadding = 16.dp,
                )
            }
        }
    }
}

@Composable
private fun Status(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun getReason(similar: SimilarSeries): String? {
    val creators = when {
        similar.hasSharedAuthor -> stringResource(MR.strings.series_shared_author)
        similar.hasSharedArtist -> stringResource(MR.strings.series_shared_artist)
        else -> null
    }
    val tags = similar.sharedTags.takeIf { it > 0 }
        ?.let { pluralStringResource(MR.plurals.series_shared_tags, count = it, it) }
    return listOfNotNull(creators, tags).joinToString(" • ").ifEmpty { null }
}
