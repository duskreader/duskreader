package mihon.feature.saved

import androidx.compose.runtime.Immutable
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.SavedData

/** What the bookmark, image, note and scenes buttons of a row show and do. */
@Immutable
data class SavedUi(
    val data: SavedData,
    val types: List<BookmarkType>,
    val actions: SavedActions,
)

interface SavedActions {
    fun onBookmarkClick(target: BookmarkTarget, typeIds: Set<Long>)

    fun onBookmarkDoubleClick(target: BookmarkTarget, typeIds: Set<Long>)

    fun onBookmarkLongClick(target: BookmarkTarget, typeIds: Set<Long>)

    fun onOpen(item: SavedItem)
}

/** A chapter or scene, with what the user can save for it. */
@Immutable
data class SavedItem(
    val target: BookmarkTarget,
    val title: String,
    val typeIds: Set<Long>,
    val bookmarked: Boolean,
    val chapterId: Long?,
    val read: Boolean,
    /** Set when this is a scene. */
    val scene: SeriesScene?,
    /** The scenes a chapter is part of. */
    val scenes: List<SeriesScene>,
    val characters: List<SeriesCharacter>,
) {
    /** The chapters whose notes and screenshots belong to this. */
    val chapterNumbers: List<Double> = scene?.chapterNumbers ?: listOf(target.chapterNumber)

    fun getScreenshots(data: SavedData): List<ChapterScreenshot> {
        return chapterNumbers.flatMap { data.screenshots[it].orEmpty() }
    }

    fun getNotes(data: SavedData): List<String> = chapterNumbers.mapNotNull { data.notes[it] }
}

data class SavedItemChapter(
    val id: Long,
    val name: String,
    val number: Double,
    val read: Boolean,
    val bookmark: Boolean,
)

fun SavedItemChapter.toSavedItem(mangaId: Long, data: SavedData, series: SeriesDetails?): SavedItem {
    val target = BookmarkTarget(mangaId, number)
    val scenes = series?.scenes.orEmpty().filter { number in it }
    val characterIds = scenes.flatMapTo(mutableSetOf()) { it.characterIds }
    return SavedItem(
        target = target,
        title = name,
        // Mihon can remove the bookmark on its own, which doesn't clear the types
        typeIds = if (bookmark) data.bookmarks[target].orEmpty() else emptySet(),
        bookmarked = bookmark,
        chapterId = id,
        read = read,
        scene = null,
        scenes = scenes,
        characters = series?.characters.orEmpty().filter { it.id in characterIds },
    )
}

fun SeriesScene.toSavedItem(
    mangaId: Long,
    title: String,
    data: SavedData,
    series: SeriesDetails,
    chapterId: Long?,
): SavedItem {
    val target = BookmarkTarget(mangaId, chapterStart, id)
    val typeIds = data.bookmarks[target].orEmpty()
    return SavedItem(
        target = target,
        title = title,
        typeIds = typeIds,
        bookmarked = typeIds.isNotEmpty(),
        chapterId = chapterId,
        read = false,
        scene = this,
        scenes = emptyList(),
        characters = series.characters.filter { it.id in characterIds },
    )
}

/** The bookmarked chapters and scenes of an entry, latest first. */
fun getSavedItems(
    mangaId: Long,
    data: SavedData,
    chapters: List<SavedItemChapter>,
    series: SeriesDetails?,
    getSceneTitle: (SeriesScene) -> String,
    includeUnbookmarked: Boolean,
): List<SavedItem> {
    val chapterItems = chapters
        .filter {
            val hasMemory = it.number in data.notes || it.number in data.screenshots
            it.bookmark || (includeUnbookmarked && hasMemory)
        }
        .distinctBy { if (it.number < 0) it.id else it.number }
        .map { it.toSavedItem(mangaId, data, series) }
    val sceneItems = series?.let { details ->
        details.scenes
            .filter { BookmarkTarget(mangaId, it.chapterStart, it.id) in data.bookmarks }
            .map { scene ->
                val chapter = chapters.find { it.number == scene.chapterStart }
                scene.toSavedItem(mangaId, getSceneTitle(scene), data, details, chapter?.id)
                    .copy(read = chapter?.read == true)
            }
    }
    return (chapterItems + sceneItems.orEmpty()).sortedByDescending { it.target.chapterNumber }
}
