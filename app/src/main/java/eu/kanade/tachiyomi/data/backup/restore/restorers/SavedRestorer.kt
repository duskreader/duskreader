package eu.kanade.tachiyomi.data.backup.restore.restorers

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupBookmarkType
import eu.kanade.tachiyomi.data.backup.models.BackupCollection
import kotlinx.coroutines.flow.first
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.repository.CollectionRepository
import mihon.domain.saved.repository.SavedRepository
import tachiyomi.domain.manga.repository.MangaRepository

/** Restores what the user saved that isn't of a single entry, next to what is already there. */
@Inject
class SavedRestorer(
    private val savedRepository: SavedRepository,
    private val collectionRepository: CollectionRepository,
    private val mangaRepository: MangaRepository,
) {

    /** Returns the ids the types have now, by their id in the backup. */
    suspend fun restoreBookmarkTypes(backupTypes: List<BackupBookmarkType>): Map<Long, Long> {
        val createdTypes = backupTypes.filter { it.id != BookmarkType.FAVORITE_ID }
        createdTypes.forEach { savedRepository.insertBookmarkType(it.name) }
        val typeIdsByName = savedRepository.getBookmarkTypesAsFlow().first().associate { it.name to it.id }
        return createdTypes.associate { it.id to typeIdsByName.getValue(it.name) } +
            (BookmarkType.FAVORITE_ID to BookmarkType.FAVORITE_ID)
    }

    /** The entries have to be restored first. */
    suspend fun restoreCollections(backupCollections: List<BackupCollection>) {
        val collectionIdsByName = collectionRepository.getAllAsFlow().first().associate { it.name to it.id }
        backupCollections.forEach { backupCollection ->
            val collectionId = collectionIdsByName[backupCollection.name]
                ?: collectionRepository.insert(backupCollection.name)
            backupCollection.items.forEach { item ->
                val manga = mangaRepository.getMangaByUrlAndSourceId(item.url, item.source)
                if (manga != null) {
                    collectionRepository.insertItem(
                        collectionId,
                        BookmarkTarget(manga.id, item.chapterNumber, item.sceneId),
                    )
                }
            }
        }
    }
}
