package mihon.domain.saved.model

import androidx.compose.runtime.Immutable
import tachiyomi.domain.manga.model.MangaCover

@Immutable
data class EntryNote(
    val title: String,
    val cover: MangaCover,
    val text: String,
)

/** A kind of bookmark. All but the favorite are created by the user. */
@Immutable
data class BookmarkType(
    val id: Long,
    val name: String,
) {
    val isFavorite: Boolean
        get() = id == FAVORITE_ID

    companion object {
        const val FAVORITE_ID = 1L
    }
}

/** A list of bookmarked chapters and scenes, in the order the user put them in. */
@Immutable
data class BookmarkCollection(
    val id: Long,
    val name: String,
    val targets: List<BookmarkTarget>,
)

/** What a bookmark is on: a chapter, or a scene that starts in it. */
@Immutable
data class BookmarkTarget(
    val mangaId: Long,
    val chapterNumber: Double,
    val sceneId: Long = CHAPTER,
) {
    val isChapter: Boolean
        get() = sceneId == CHAPTER

    companion object {
        const val CHAPTER = 0L
    }
}

/**
 * A place in a chapter.
 *
 * @param page The index of the page.
 * @param offset How far down the page it is, from 0 to 1.
 */
@Immutable
data class PagePosition(
    val page: Int,
    val offset: Float,
)

@Immutable
data class ChapterScreenshot(
    val id: Long,
    val mangaId: Long,
    val chapterNumber: Double,
    val fileName: String,
    /** Null while the file isn't found. */
    val uri: String? = null,
    /** Where it was taken, or null when the user added the image. */
    val position: PagePosition? = null,
)

/** The bookmarks, notes and screenshots of one library entry. Notes and screenshots are kept by chapter number. */
@Immutable
data class SavedData(
    val bookmarks: Map<BookmarkTarget, Set<Long>> = emptyMap(),
    val notes: Map<Double, String> = emptyMap(),
    val screenshots: Map<Double, List<ChapterScreenshot>> = emptyMap(),
)
