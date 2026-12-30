package mihon.feature.collections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.kanade.presentation.manga.components.getChapterRange
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.BookmarksViewModel
import mihon.feature.saved.SavedItem
import mihon.feature.saved.getSavedItems

data class CollectionItem(
    val entry: BookmarksViewModel.Entry,
    val item: SavedItem,
)

/** Everything that is bookmarked now. Collections can still hold a chapter whose bookmark was removed in a list. */
@Composable
fun rememberCollectionItems(
    entries: List<BookmarksViewModel.Entry>,
    saved: Map<Long, SavedData>,
): Map<BookmarkTarget, CollectionItem> {
    val getSceneTitle = getChapterRange()
    return remember(entries, saved) {
        entries.flatMap { entry ->
            val mangaId = entry.cover.mangaId
            getSavedItems(
                mangaId = mangaId,
                data = saved[mangaId] ?: SavedData(),
                chapters = entry.chapters,
                series = entry.series,
                getSceneTitle = getSceneTitle,
                includeUnbookmarked = false,
            )
                .map { CollectionItem(entry, it) }
        }
            .associateBy { it.item.target }
    }
}

fun BookmarkCollection.getItems(items: Map<BookmarkTarget, CollectionItem>): List<CollectionItem> {
    return targets.mapNotNull { items[it] }
}
