package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import mihon.domain.privacy.interactor.GetHiddenManga
import mihon.domain.privacy.interactor.withoutHidden
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.EntryNote
import mihon.domain.saved.model.SavedChapter
import mihon.domain.saved.model.SavedData
import mihon.domain.saved.repository.SavedRepository

@Inject
class GetSaved(
    private val repository: SavedRepository,
    private val getHiddenManga: GetHiddenManga,
) {

    /** What the user saved, by entry id. */
    fun subscribe(): Flow<Map<Long, SavedData>> {
        return combine(repository.getAllAsFlow(), getHiddenManga.subscribe()) { saved, hiddenIds -> saved - hiddenIds }
    }

    /** Every chapter of the entries that have anything saved. */
    fun subscribeChapters(): Flow<List<SavedChapter>> {
        return repository.getChaptersAsFlow().withoutHidden(getHiddenManga.subscribe()) { it.mangaCover.mangaId }
    }

    fun subscribeEntryNotes(): Flow<List<EntryNote>> {
        return repository.getEntryNotesAsFlow().withoutHidden(getHiddenManga.subscribe()) { it.cover.mangaId }
    }

    fun subscribeBookmarkTypes(): Flow<List<BookmarkType>> = repository.getBookmarkTypesAsFlow()
}
