package eu.kanade.presentation.manga.components

import android.content.Context
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.util.seriesErrorMessage
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.ui.manga.SeriesOpinionViewModel
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesOpinion
import mihon.domain.pornhwadb.model.SeriesReview
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Favorite
import mihon.icons.materialsymbols.rounded.Star
import mihon.icons.materialsymbols.rounded.StarHalf
import mihon.icons.materialsymbols.roundedfilled.Favorite
import mihon.icons.materialsymbols.roundedfilled.Star
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val STARS = 5

/** The user's own rating of a series on Pornhwa Database, along with the reviews others wrote. */
@Composable
fun SeriesOpinionSheet(
    details: SeriesDetails,
    onOpenWebsite: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val viewModel = assistedMetroViewModel<SeriesOpinionViewModel, SeriesOpinionViewModel.Factory>(
        key = "opinion-${details.seriesId}",
    ) { create(details.seriesId) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.loadOpinion()
        if (viewModel.state.value.reviews.isEmpty()) viewModel.loadReviews()
    }

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        LazyColumn(contentPadding = PaddingValues(vertical = 24.dp)) {
            item(key = "title") {
                Text(
                    text = details.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            item(key = "opinion") {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    val opinion = state.opinion
                    val error = state.opinionError
                    when {
                        error != null -> LoadError(error, onRetry = viewModel::loadOpinion)
                        opinion == null -> Loading()
                        opinion.status == null -> AddToLibrary(enabled = !state.isSending, onAdd = viewModel::add)
                        else -> Opinion(
                            opinion = opinion,
                            enabled = !state.isSending,
                            onRate = viewModel::rate,
                            onFavoriteChange = viewModel::setFavorite,
                        )
                    }
                    state.sendError?.let {
                        Text(
                            text = with(LocalContext.current) { getSendErrorMessage(it) },
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            item(key = "reviews") {
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, top = 8.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(MR.strings.series_reviews),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    // Reviews can only be written there
                    TextButton(onClick = onOpenWebsite) {
                        Text(text = stringResource(MR.strings.series_write_review))
                    }
                }
            }
            items(items = state.reviews, key = { it.id }) { Review(it) }
            item(key = "reviews-status") {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    val error = state.reviewsError
                    when {
                        error != null -> LoadError(error, onRetry = viewModel::loadReviews)
                        state.isLoadingReviews -> Loading()
                        state.reviews.isEmpty() -> Text(
                            text = stringResource(MR.strings.series_reviews_empty),
                            modifier = Modifier.secondaryItemAlpha(),
                        )
                        state.hasMoreReviews -> TextButton(onClick = viewModel::loadReviews) {
                            Text(text = stringResource(MR.strings.series_reviews_more))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun LoadError(error: Exception, onRetry: () -> Unit) {
    Text(text = with(LocalContext.current) { error.seriesErrorMessage })
    TextButton(onClick = onRetry) { Text(text = stringResource(MR.strings.action_retry)) }
}

@Composable
private fun AddToLibrary(enabled: Boolean, onAdd: (ReadingStatus) -> Unit) {
    Text(text = stringResource(MR.strings.series_add_to_rate))
    FlowRow(
        modifier = Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        STATUSES.forEach { (status, label) ->
            OutlinedButton(onClick = { onAdd(status) }, enabled = enabled) { Text(text = stringResource(label)) }
        }
    }
}

@Composable
private fun Opinion(
    opinion: SeriesOpinion,
    enabled: Boolean,
    onRate: (Double?) -> Unit,
    onFavoriteChange: (Boolean) -> Unit,
) {
    val rating = opinion.rating.value
    Row(verticalAlignment = Alignment.CenterVertically) {
        StarsInput(rating = rating, enabled = enabled, onRate = onRate)
        Text(
            text = rating?.let(::formatRating).orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f),
        )
        val favoriteLabel = stringResource(MR.strings.series_favorite)
        IconToggleButton(checked = opinion.isFavorite, onCheckedChange = onFavoriteChange, enabled = enabled) {
            Icon(
                imageVector = if (opinion.isFavorite) {
                    MaterialSymbols.RoundedFilled.Favorite
                } else {
                    MaterialSymbols.Rounded.Favorite
                },
                contentDescription = favoriteLabel,
            )
        }
    }
    val note = when {
        rating == null -> MR.strings.series_rate_hint
        opinion.rating.isPending -> MR.strings.series_rating_pending
        else -> null
    }
    if (note != null) {
        Text(
            text = stringResource(note),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .padding(top = 4.dp)
                .secondaryItemAlpha(),
        )
    }
    if (rating != null) {
        FilledTonalButton(
            onClick = { onRate(null) },
            enabled = enabled,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text(text = stringResource(MR.strings.series_remove_rating))
        }
    }
}

/** Stars that are tapped to rate, where the first half of each one is worth half a star. */
@Composable
private fun StarsInput(
    rating: Double?,
    enabled: Boolean,
    onRate: (Double) -> Unit,
) {
    val currentOnRate by rememberUpdatedState(onRate)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val label = stringResource(MR.strings.series_your_rating)
    val description = rating?.let(::formatRating) ?: stringResource(MR.strings.series_not_rated)
    Stars(
        rating = rating ?: 0.0,
        size = 40.dp,
        modifier = Modifier
            .pointerInput(enabled, isRtl) {
                if (!enabled) return@pointerInput
                detectTapGestures {
                    val fraction = (it.x / size.width).let { x -> if (isRtl) 1 - x else x }
                    val halfStars = ceil(fraction * STARS * 2).coerceIn(1f, STARS * 2f)
                    currentOnRate(halfStars / 2.0)
                }
            }
            .semantics {
                contentDescription = label
                stateDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = rating?.toFloat() ?: 0f,
                    range = 0f..STARS.toFloat(),
                    steps = STARS * 2 - 1,
                )
                setProgress {
                    val halfStars = (it * 2).roundToInt()
                    if (!enabled || halfStars !in 1..STARS * 2) return@setProgress false
                    currentOnRate(halfStars / 2.0)
                    true
                }
            },
    )
}

@Composable
private fun Stars(rating: Double, size: Dp, modifier: Modifier = Modifier) {
    Row(modifier = modifier) {
        repeat(STARS) { index ->
            Icon(
                imageVector = when {
                    rating >= index + 1 -> MaterialSymbols.RoundedFilled.Star
                    rating >= index + 0.5 -> MaterialSymbols.Rounded.StarHalf
                    else -> MaterialSymbols.Rounded.Star
                },
                contentDescription = null,
                modifier = Modifier.size(size),
            )
        }
    }
}

@Composable
private fun Review(review: SeriesReview) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = review.userName ?: stringResource(MR.strings.series_review_anonymous),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f, fill = false),
            )
            review.userRating?.let {
                val description = formatRating(it)
                Stars(
                    rating = it,
                    size = 16.dp,
                    modifier = Modifier.semantics { contentDescription = description },
                )
            }
        }
        Text(text = review.text, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = relativeDateText(review.createdAt),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.secondaryItemAlpha(),
        )
    }
}

private fun formatRating(rating: Double): String = String.format(Locale.getDefault(), "%.1f / %d", rating, STARS)

/** The opinion was read before with the same key, so then it's the change that isn't allowed. */
context(context: Context)
private fun getSendErrorMessage(error: Exception): String {
    return if (error is HttpException && error.code == 403) {
        context.stringResource(MR.strings.series_opinion_forbidden)
    } else {
        error.seriesErrorMessage
    }
}

private val STATUSES: List<Pair<ReadingStatus, StringResource>> = listOf(
    ReadingStatus.Reading to MR.strings.reading,
    ReadingStatus.Completed to MR.strings.completed,
    ReadingStatus.PlanToRead to MR.strings.plan_to_read,
)
