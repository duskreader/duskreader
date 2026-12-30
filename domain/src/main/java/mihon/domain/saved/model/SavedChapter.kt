package mihon.domain.saved.model

import tachiyomi.domain.manga.model.MangaCover

data class SavedChapter(
    val mangaTitle: String,
    val mangaCover: MangaCover,
    val chapterId: Long,
    val name: String,
    val chapterNumber: Double,
    val read: Boolean,
    val bookmark: Boolean,
)
