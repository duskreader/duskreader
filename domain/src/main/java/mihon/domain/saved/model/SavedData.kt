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

/**
 * How the user changed an image, which stays as it is in its file. The part to keep is relative to the size of the image,
 * and is cut out before the image is flipped.
 */
@Immutable
data class ImageEdit(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    val isFlipped: Boolean = false,
) {
    val isCropped: Boolean
        get() = left > 0f || top > 0f || right < 1f || bottom < 1f

    companion object {
        val None = ImageEdit()
    }
}

@Immutable
data class ChapterScreenshot(
    val id: Long,
    val mangaId: Long,
    val chapterNumber: Double,
    val fileName: String,
    /** Null while the file isn't found. */
    val uri: String? = null,
    /** False while the files are still looked for. */
    val isMissing: Boolean = false,
    /** Where it was taken, or null when the user added the image. */
    val position: PagePosition? = null,
    val edit: ImageEdit = ImageEdit.None,
) {
    val hasChapter: Boolean
        get() = chapterNumber != NO_CHAPTER

    companion object {
        /** For an image that only belongs to an entry. A chapter whose number isn't known has -1. */
        const val NO_CHAPTER = -2.0
    }
}

/** The bookmarks, notes and screenshots of one library entry. Notes and screenshots are kept by chapter number. */
@Immutable
data class SavedData(
    val bookmarks: Map<BookmarkTarget, Set<Long>> = emptyMap(),
    val notes: Map<Double, String> = emptyMap(),
    val screenshots: Map<Double, List<ChapterScreenshot>> = emptyMap(),
)
