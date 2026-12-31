package mihon.domain.saved.repository

import kotlinx.coroutines.flow.Flow
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.EntryNote
import mihon.domain.saved.model.ImageEdit
import mihon.domain.saved.model.PagePosition
import mihon.domain.saved.model.SavedChapter
import mihon.domain.saved.model.SavedData
import java.io.InputStream

interface SavedRepository {

    /** By entry id. */
    fun getAllAsFlow(): Flow<Map<Long, SavedData>>

    /** Every chapter of the entries that have anything saved. */
    fun getChaptersAsFlow(): Flow<List<SavedChapter>>

    fun getEntryNotesAsFlow(): Flow<List<EntryNote>>

    fun getBookmarkTypesAsFlow(): Flow<List<BookmarkType>>

    suspend fun insertBookmarkType(name: String)

    suspend fun deleteBookmarkType(typeId: Long)

    /** Replaces the types [target] is bookmarked with. */
    suspend fun setBookmark(target: BookmarkTarget, typeIds: Set<Long>)

    suspend fun setNote(mangaId: Long, chapterNumber: Double, text: String)

    suspend fun addScreenshot(
        mangaId: Long,
        chapterNumber: Double,
        image: InputStream,
        position: PagePosition?,
    ): ChapterScreenshot

    suspend fun setImageEdit(screenshotId: Long, edit: ImageEdit)

    suspend fun deleteScreenshot(screenshot: ChapterScreenshot)
}
