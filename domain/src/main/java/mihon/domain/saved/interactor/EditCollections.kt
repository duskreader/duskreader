package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.repository.CollectionRepository

/** Changes the collections and what is in them. */
@Inject
class EditCollections(
    private val repository: CollectionRepository,
    private val setBookmark: SetBookmark,
) {

    /** Returns the id of the new collection. */
    suspend fun create(name: String): Long = repository.insert(name.trim())

    suspend fun rename(id: Long, name: String) = repository.rename(id, name.trim())

    suspend fun reorder(ids: List<Long>) = repository.reorder(ids)

    suspend fun delete(id: Long) = repository.delete(id)

    /**
     * Adds [target], which is bookmarked with [typeIds]. Only bookmarks can be in a collection, so anything else is
     * bookmarked first. Returns the types it is bookmarked with now.
     */
    suspend fun add(id: Long, target: BookmarkTarget, typeIds: Set<Long>): Set<Long> {
        val newTypeIds = typeIds.ifEmpty { setBookmark.toggleLastType(target, typeIds) }
        repository.insertItem(id, target)
        return newTypeIds
    }

    suspend fun remove(id: Long, target: BookmarkTarget) = repository.deleteItem(id, target)

    suspend fun reorderItems(id: Long, targets: List<BookmarkTarget>) = repository.reorderItems(id, targets)
}
