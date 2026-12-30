package mihon.domain.stats.model

import mihon.domain.pornhwadb.model.SeriesCharacter
import kotlin.time.Instant

enum class ReadingPeriod {
    Month,
    Year,
    AllTime,
}

/** What was read the most, by chapters. */
data class ReadingHighlights(
    val chapterCount: Int,
    val tags: List<Named>,
    val artists: List<Named>,
    val characters: List<Character>,
) {

    data class Named(
        val name: String,
        val chapterCount: Int,
    )

    /** @param chapterCount The read chapters with a scene of the [character]. */
    data class Character(
        val mangaId: Long,
        val character: SeriesCharacter,
        val chapterCount: Int,
    )
}

/** @param readAt When the chapter was last open, or null if it was only marked as read. */
data class ReadChapter(
    val mangaId: Long,
    val chapterId: Long,
    val chapterNumber: Double,
    val readAt: Instant?,
)

data class ReadManga(
    val id: Long,
    val genre: List<String>,
    val author: String?,
    val artist: String?,
)
