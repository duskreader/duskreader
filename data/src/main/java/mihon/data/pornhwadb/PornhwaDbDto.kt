package mihon.data.pornhwadb

import kotlinx.serialization.Serializable
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesRating
import mihon.domain.pornhwadb.model.SeriesReview
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.SimilarSeries
import kotlin.time.Instant

@Serializable
internal data class PornhwaDbResponse<T>(val data: T)

@Serializable
internal data class IdDto(val id: Long)

@Serializable
internal data class SeriesSearchResultDto(
    val id: Long,
    val title: String,
    val coverImage: String? = null,
    val authors: List<String>? = null,
    val artists: List<String>? = null,
) {
    fun toSearchResult() = SeriesSearchResult(
        id = id,
        title = title,
        coverUrl = coverImage,
        creators = (authors.orEmpty() + artists.orEmpty()).distinct(),
    )
}

@Serializable
internal data class SimilarSeriesDto(
    val id: Long,
    val title: String,
    val coverImage: String? = null,
    val authors: List<String>? = null,
    val artists: List<String>? = null,
    val sharedTags: Int = 0,
    val hasSharedAuthor: Boolean = false,
    val hasSharedArtist: Boolean = false,
) {
    fun toSimilarSeries() = SimilarSeries(
        series = SeriesSearchResultDto(id, title, coverImage, authors, artists).toSearchResult(),
        sharedTags = sharedTags,
        hasSharedAuthor = hasSharedAuthor,
        hasSharedArtist = hasSharedArtist,
    )
}

@Serializable
internal data class AlternativeTitlesDto(val alternativeTitles: List<String>? = null)

@Serializable
internal data class ReadingProgressDto(
    val pornhwa: IdDto,
    val status: ReadingStatus,
    val currentChapter: Int? = null,
    val isPrivate: Boolean,
) {
    fun toReadingProgress() = ReadingProgress(status, currentChapter, isPrivate)
}

@Serializable
internal data class ReadingProgressUpdateDto(
    val status: ReadingStatus,
    val currentChapter: Int?,
    val isPrivate: Boolean,
)

@Serializable
internal data class RatingDto(val rating: Double? = null, val pendingRating: Double? = null) {
    fun toSeriesRating() = SeriesRating(value = pendingRating ?: rating, isPending = pendingRating != null)
}

@Serializable
internal data class RatingUpdateDto(val rating: Double)

@Serializable
internal data class RatingUpdateResultDto(val rating: Double, val moderationStatus: String) {
    fun toSeriesRating() = SeriesRating(value = rating, isPending = moderationStatus == "pending")
}

@Serializable
internal data class FavoriteDto(val favorited: Boolean)

@Serializable
internal data class ReviewDto(
    val id: Long,
    val reviewText: String,
    val userDisplayName: String? = null,
    val userRating: Double? = null,
    val createdAt: Instant,
) {
    fun toSeriesReview() = SeriesReview(id, reviewText, userDisplayName, userRating, createdAt)
}

@Serializable
internal data class SeriesDto(
    val id: Long,
    val slug: String,
    val title: String,
    val characters: List<CharacterDto>? = null,
    val chapters: List<SceneDto>? = null,
)

@Serializable
internal data class CharacterDto(
    val id: Long,
    val name: String,
    val image: String? = null,
    val role: String? = null,
    val description: String? = null,
) {
    fun toCharacter() = SeriesCharacter(id, name, image, role, description?.ifBlank { null })
}

/** The API calls these chapters, but each one is a scene and the chapters it spans. */
@Serializable
internal data class SceneDto(
    val id: Long,
    val chapterStart: Double,
    val chapterEnd: Double? = null,
    val description: String? = null,
    val tags: List<String>? = null,
    val characters: List<IdDto>? = null,
) {
    fun toScene() = SeriesScene(
        id = id,
        chapterStart = chapterStart,
        chapterEnd = chapterEnd,
        description = description?.ifBlank { null },
        tags = tags.orEmpty(),
        characterIds = characters.orEmpty().map { it.id },
    )
}
