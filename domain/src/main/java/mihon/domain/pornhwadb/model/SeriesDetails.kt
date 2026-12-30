package mihon.domain.pornhwadb.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** What Pornhwa Database knows about the series a library entry was matched with. */
@Immutable
data class SeriesDetails(
    val seriesId: Long,
    val slug: String,
    val title: String,
    val hasGallery: Boolean,
    val characters: List<SeriesCharacter>,
    val scenes: List<SeriesScene>,
    val fetchedAt: Instant,
) {
    val url: String
        get() = "$WEBSITE_URL/pornhwa/$seriesId/$slug"

    val galleryUrl: String
        get() = "$url/gallery"

    companion object {
        const val WEBSITE_URL = "https://pornhwadb.com"
    }
}

@Immutable
@Serializable
data class SeriesCharacter(
    val id: Long,
    val name: String,
    val image: String?,
    val role: String?,
    val description: String?,
)

@Immutable
@Serializable
data class SeriesScene(
    val id: Long,
    val chapterStart: Double,
    val chapterEnd: Double?,
    val description: String?,
    val tags: List<String>,
    val characterIds: List<Long>,
) {
    /** The first chapter, then every whole chapter up to the last. */
    val chapterNumbers: List<Double>
        get() {
            val end = chapterEnd ?: return listOf(chapterStart)
            return listOf(chapterStart) + (chapterStart.toInt() + 1..end.toInt()).map { it.toDouble() }
        }

    operator fun contains(chapterNumber: Double): Boolean = chapterNumber in chapterStart..(chapterEnd ?: chapterStart)
}
