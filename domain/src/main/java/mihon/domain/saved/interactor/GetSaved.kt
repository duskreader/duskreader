package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.EntryNote
import mihon.domain.saved.model.SavedChapter
import mihon.domain.saved.model.SavedData
import mihon.domain.saved.repository.SavedRepository

@Inject
class GetSaved(
    private val repository: SavedRepository,
) {

    /** What the user saved, by entry id. */
    fun subscribe(): Flow<Map<Long, SavedData>> = repository.getAllAsFlow()

    /** Every chapter of the entries that have anything saved. */
    fun subscribeChapters(): Flow<List<SavedChapter>> = repository.getChaptersAsFlow()

    fun subscribeEntryNotes(): Flow<List<EntryNote>> = repository.getEntryNotesAsFlow()

    fun subscribeBookmarkTypes(): Flow<List<BookmarkType>> = repository.getBookmarkTypesAsFlow()
}
