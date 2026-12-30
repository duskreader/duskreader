package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.repository.CollectionRepository

@Inject
class GetCollections(
    private val repository: CollectionRepository,
) {

    fun subscribe(): Flow<List<BookmarkCollection>> = repository.getAllAsFlow()
}
