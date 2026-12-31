package eu.kanade.tachiyomi.data.backup.create.creators

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupBookmarkType
import eu.kanade.tachiyomi.data.backup.models.BackupCollection
import eu.kanade.tachiyomi.data.backup.models.BackupCollectionItem
import kotlinx.coroutines.flow.first
import mihon.domain.saved.repository.CollectionRepository
import mihon.domain.saved.repository.SavedRepository
import tachiyomi.domain.manga.model.Manga

/** Backs up what the user saved that isn't of a single entry. */
@Inject
class SavedBackupCreator(
    private val savedRepository: SavedRepository,
    private val collectionRepository: CollectionRepository,
) {

    suspend fun createBookmarkTypes(): List<BackupBookmarkType> {
        return savedRepository.getBookmarkTypesAsFlow().first().map { BackupBookmarkType(it.id, it.name) }
    }

    /** @param mangas The entries in the backup. */
    suspend fun createCollections(mangas: List<Manga>): List<BackupCollection> {
        val mangasById = mangas.associateBy { it.id }
        return collectionRepository.getAllAsFlow().first().map { collection ->
            BackupCollection(
                name = collection.name,
                items = collection.targets.mapNotNull { target ->
                    mangasById[target.mangaId]?.let { manga ->
                        BackupCollectionItem(manga.source, manga.url, target.chapterNumber, target.sceneId)
                    }
                },
            )
        }
    }
}
