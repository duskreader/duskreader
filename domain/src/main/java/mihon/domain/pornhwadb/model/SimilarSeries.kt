package mihon.domain.pornhwadb.model

import androidx.compose.runtime.Immutable

/** A series that is suggested for what it has in common with another one. */
@Immutable
data class SimilarSeries(
    val series: SeriesSearchResult,
    val sharedTags: Int,
    val hasSharedAuthor: Boolean,
    val hasSharedArtist: Boolean,
)
