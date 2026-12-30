package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import mihon.domain.privacy.interactor.GetHiddenManga
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.repository.CollectionRepository

@Inject
class GetCollections(
    private val repository: CollectionRepository,
    private val getHiddenManga: GetHiddenManga,
) {

    fun subscribe(): Flow<List<BookmarkCollection>> {
        return combine(repository.getAllAsFlow(), getHiddenManga.subscribe()) { collections, hiddenIds ->
            collections.map { collection ->
                collection.copy(targets = collection.targets.filterNot { it.mangaId in hiddenIds })
            }
        }
    }
}
