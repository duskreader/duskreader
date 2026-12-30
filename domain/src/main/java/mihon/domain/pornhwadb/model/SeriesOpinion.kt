package mihon.domain.pornhwadb.model

import androidx.compose.runtime.Immutable
import kotlin.time.Instant

/**
 * What the user thinks of a series.
 *
 * @param status null when the series isn't in the user's library on Pornhwa Database, where it has to be to rate it.
 */
@Immutable
data class SeriesOpinion(
    val status: ReadingStatus?,
    val rating: SeriesRating,
    val isFavorite: Boolean,
)

/**
 * @param value from 0.5 to 5, or null when the user didn't rate the series.
 * @param isPending whether a moderator still has to accept it.
 */
@Immutable
data class SeriesRating(
    val value: Double?,
    val isPending: Boolean,
)

/** What a member of Pornhwa Database wrote about a series. */
@Immutable
data class SeriesReview(
    val id: Long,
    val text: String,
    val userName: String?,
    val userRating: Double?,
    val createdAt: Instant,
)
