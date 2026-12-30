package mihon.feature.saved

import androidx.compose.runtime.Immutable
import eu.kanade.domain.ui.BookmarkSort
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.components.FILTER_NOTES
import mihon.feature.saved.components.matchesFilter
import kotlin.time.Instant

/** What is listed for one entry in Bookmarks. */
@Immutable
data class BookmarkGroup(
    val entry: BookmarksViewModel.Entry,
    val data: SavedData,
    val items: List<SavedItem>,
    val note: String?,
) {
    val mangaId: Long
        get() = entry.cover.mangaId

    val count: Int
        get() = items.size + if (note == null) 0 else 1
}

fun BookmarksViewModel.Entry.toGroup(data: SavedData, getSceneTitle: (SeriesScene) -> String): BookmarkGroup {
    val items = getSavedItems(
        mangaId = cover.mangaId,
        data = data,
        chapters = chapters,
        series = series,
        getSceneTitle = getSceneTitle,
        includeUnbookmarked = true,
    )
    return BookmarkGroup(entry = this, data = data, items = items, note = note)
}

/**
 * Keeps what matches [query] and [filter]. Chapters that only have a note or image, and notes of entries, are left out
 * unless they are searched for.
 */
fun List<BookmarkGroup>.search(query: String, filter: Long?): List<BookmarkGroup> = mapNotNull { group ->
    val titleMatches = query.isEmpty() || group.entry.title.contains(query, ignoreCase = true)
    val items = group.items.filter { item ->
        val textMatches = query.isNotEmpty() && item.contains(query, group.data)
        val isListed = titleMatches && (item.bookmarked || filter == FILTER_NOTES)
        (textMatches || isListed) && item.matchesFilter(filter, group.data)
    }
    val noteMatches = query.isNotEmpty() && group.note.orEmpty().contains(query, ignoreCase = true)
    val note = group.note.takeIf {
        when (filter) {
            null -> noteMatches
            FILTER_NOTES -> noteMatches || titleMatches
            else -> false
        }
    }
    group.copy(items = items, note = note).takeIf { it.count > 0 }
}

fun List<BookmarkGroup>.sortedWith(sort: BookmarkSort): List<BookmarkGroup> = when (sort) {
    BookmarkSort.LastRead -> sortedByDescending { it.entry.lastRead ?: Instant.DISTANT_PAST }
    BookmarkSort.Title -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.entry.title })
    BookmarkSort.Count -> sortedByDescending { it.count }
}

private fun SavedItem.contains(query: String, data: SavedData): Boolean {
    val texts = characters.map { it.name } + getNotes(data) + title
    return texts.any { it.contains(query, ignoreCase = true) }
}
