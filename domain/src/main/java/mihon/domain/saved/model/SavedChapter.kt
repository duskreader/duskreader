package mihon.domain.saved.model

import tachiyomi.domain.manga.model.MangaCover
import kotlin.time.Instant

data class SavedChapter(
    val mangaTitle: String,
    val mangaCover: MangaCover,
    val chapterId: Long,
    val name: String,
    val chapterNumber: Double,
    val read: Boolean,
    val bookmark: Boolean,
    /** When it was last opened, or null when it never was. */
    val readAt: Instant?,
)
