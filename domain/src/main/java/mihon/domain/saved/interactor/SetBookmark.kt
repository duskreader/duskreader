package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.repository.SavedRepository
import mihon.domain.saved.service.BookmarkPreferences

/** Changes the types of a bookmark. Each function takes the types it has now, and returns the new ones. */
@Inject
class SetBookmark(
    private val repository: SavedRepository,
    private val preferences: BookmarkPreferences,
) {

    suspend fun toggleLastType(target: BookmarkTarget, typeIds: Set<Long>): Set<Long> {
        return toggle(target, typeIds, preferences.lastTypeId.get())
    }

    suspend fun toggleFavorite(target: BookmarkTarget, typeIds: Set<Long>): Set<Long> {
        return toggle(target, typeIds, BookmarkType.FAVORITE_ID)
    }

    /** Toggles a type picked from the list, which makes it the last used one. */
    suspend fun toggleType(target: BookmarkTarget, typeIds: Set<Long>, typeId: Long): Set<Long> {
        if (typeId !in typeIds) preferences.lastTypeId.set(typeId)
        return toggle(target, typeIds, typeId)
    }

    suspend fun remove(targets: List<BookmarkTarget>) {
        targets.forEach { repository.setBookmark(it, emptySet()) }
    }

    suspend fun createType(name: String) {
        repository.insertBookmarkType(name)
    }

    suspend fun deleteType(typeId: Long) {
        repository.deleteBookmarkType(typeId)
        if (preferences.lastTypeId.get() == typeId) preferences.lastTypeId.delete()
    }

    private suspend fun toggle(target: BookmarkTarget, typeIds: Set<Long>, typeId: Long): Set<Long> {
        val newTypeIds = if (typeId in typeIds) typeIds - typeId else typeIds + typeId
        repository.setBookmark(target, newTypeIds)
        return newTypeIds
    }
}
