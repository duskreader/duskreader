package mihon.domain.saved.repository

import kotlinx.coroutines.flow.Flow
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.model.BookmarkTarget

interface CollectionRepository {

    fun getAllAsFlow(): Flow<List<BookmarkCollection>>

    suspend fun insert(name: String)

    suspend fun rename(id: Long, name: String)

    suspend fun reorder(ids: List<Long>)

    suspend fun delete(id: Long)

    suspend fun insertItem(id: Long, target: BookmarkTarget)

    suspend fun reorderItems(id: Long, targets: List<BookmarkTarget>)

    suspend fun deleteItem(id: Long, target: BookmarkTarget)
}
