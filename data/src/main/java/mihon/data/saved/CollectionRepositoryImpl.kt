package mihon.data.saved

import app.cash.sqldelight.async.coroutines.awaitAsOne
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.repository.CollectionRepository
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class CollectionRepositoryImpl(
    private val database: Database,
) : CollectionRepository {

    private val queries get() = database.collectionQueries

    override fun getAllAsFlow(): Flow<List<BookmarkCollection>> {
        return queries.getCollections().subscribeToList().map { rows ->
            rows.groupBy { it.id }.map { (id, items) ->
                BookmarkCollection(
                    id = id,
                    name = items.first().name,
                    // An empty collection has one row without an item
                    targets = items.mapNotNull { item ->
                        item.manga_id?.let { BookmarkTarget(it, item.chapter_number!!, item.scene_id!!) }
                    },
                )
            }
        }
    }

    override suspend fun insert(name: String): Long = queries.insert(name).awaitAsOne()

    override suspend fun rename(id: Long, name: String) {
        queries.rename(name, id)
    }

    override suspend fun reorder(ids: List<Long>) {
        database.transaction {
            ids.forEachIndexed { index, id -> queries.setSort(index.toLong(), id) }
        }
    }

    override suspend fun delete(id: Long) {
        queries.delete(id)
    }

    override suspend fun insertItem(id: Long, target: BookmarkTarget) {
        queries.insertItem(id, target.mangaId, target.chapterNumber, target.sceneId)
    }

    override suspend fun reorderItems(id: Long, targets: List<BookmarkTarget>) {
        database.transaction {
            targets.forEachIndexed { index, target ->
                queries.setItemSort(index.toLong(), id, target.mangaId, target.chapterNumber, target.sceneId)
            }
        }
    }

    override suspend fun deleteItem(id: Long, target: BookmarkTarget) {
        queries.deleteItem(id, target.mangaId, target.chapterNumber, target.sceneId)
    }
}
