package tachiyomi.domain.backup.model

import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.saved.model.ImageEdit
import mihon.domain.saved.model.PagePosition
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.track.model.Track
import kotlin.time.Instant

data class RestoredManga(
    val manga: Manga,
    val chapters: List<Chapter>,
    val categoryIds: List<Long>,
    val history: List<RestoredHistory>,
    val tracks: List<Track>,
    val excludedScanlators: List<String>,
    val bookmarks: List<RestoredBookmark>,
    /** By chapter number. */
    val chapterNotes: Map<Double, String>,
    val images: List<RestoredImage>,
    val seriesDetails: SeriesDetails?,
)

data class RestoredBookmark(
    val chapterNumber: Double,
    val sceneId: Long,
    val typeIds: Set<Long>,
)

data class RestoredImage(
    val fileName: String,
    val chapterNumber: Double,
    val position: PagePosition?,
    val edit: ImageEdit,
)

data class RestoredHistory(
    val chapterUrl: String,
    val readAt: Instant?,
    val readDuration: Long,
)
