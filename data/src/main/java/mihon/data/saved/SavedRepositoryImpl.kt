package mihon.data.saved

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.EntryNote
import mihon.domain.saved.model.ImageEdit
import mihon.domain.saved.model.PagePosition
import mihon.domain.saved.model.SavedChapter
import mihon.domain.saved.model.SavedData
import mihon.domain.saved.repository.SavedRepository
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import tachiyomi.domain.chapter.model.toChapterNumber
import tachiyomi.domain.manga.model.MangaCover
import java.io.InputStream

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class SavedRepositoryImpl(
    private val database: Database,
    private val imageStore: SavedImageStore,
) : SavedRepository {

    override fun getAllAsFlow(): Flow<Map<Long, SavedData>> {
        val bookmarks = database.savedQueries
            .getBookmarks { mangaId, chapterNumber, sceneId, typeId ->
                BookmarkTarget(mangaId, chapterNumber, sceneId) to typeId
            }
            .subscribeToList()
        val notes = database.savedQueries.getNotes(::Triple).subscribeToList()
        val screenshots = database.savedQueries
            .getScreenshots {
                    id,
                    mangaId,
                    chapterNumber,
                    fileName,
                    page,
                    pageOffset,
                    cropLeft,
                    cropTop,
                    cropRight,
                    cropBottom,
                    isFlipped,
                ->
                ChapterScreenshot(
                    id = id,
                    mangaId = mangaId,
                    chapterNumber = chapterNumber,
                    fileName = fileName,
                    position = page?.let { PagePosition(it.toInt(), pageOffset?.toFloat() ?: 0f) },
                    edit = ImageEdit(
                        left = cropLeft.toFloat(),
                        top = cropTop.toFloat(),
                        right = cropRight.toFloat(),
                        bottom = cropBottom.toFloat(),
                        isFlipped = isFlipped,
                    ),
                )
            }
            .subscribeToList()

        return combine(bookmarks, notes, screenshots, imageStore.files) {
                allBookmarks,
                allNotes,
                allScreenshots,
                files,
            ->
            val bookmarksByManga = allBookmarks.groupBy { (target, _) -> target.mangaId }
            val notesByManga = allNotes.groupBy { (mangaId, _, _) -> mangaId }
            val screenshotsByManga = allScreenshots
                .map {
                    it.copy(
                        uri = files?.get(it.fileName)?.toString(),
                        isMissing =
                        files?.contains(it.fileName) == false,
                    )
                }
                .groupBy { it.mangaId }
            (bookmarksByManga.keys + notesByManga.keys + screenshotsByManga.keys).associateWith { mangaId ->
                SavedData(
                    bookmarks = bookmarksByManga[mangaId].orEmpty()
                        .groupBy({ it.first }, { it.second })
                        .mapValues { (_, typeIds) -> typeIds.toSet() },
                    notes = notesByManga[mangaId].orEmpty().associate { (_, chapterNumber, text) ->
                        chapterNumber to text
                    },
                    screenshots = screenshotsByManga[mangaId].orEmpty().groupBy { it.chapterNumber },
                )
            }
        }
    }

    override fun getChaptersAsFlow(): Flow<List<SavedChapter>> {
        return database.savedQueries.getSavedChapters {
                mangaId,
                mangaTitle,
                sourceId,
                favorite,
                coverUrl,
                coverLastModified,
                chapterId,
                name,
                number,
                read,
                bookmark,
                readAt,
            ->
            SavedChapter(
                mangaTitle = mangaTitle,
                mangaCover = MangaCover(mangaId, sourceId, favorite, coverUrl, coverLastModified),
                chapterId = chapterId,
                name = name,
                chapterNumber = number.toChapterNumber(),
                read = read,
                bookmark = bookmark,
                readAt = readAt,
            )
        }
            .subscribeToList()
    }

    override fun getEntryNotesAsFlow(): Flow<List<EntryNote>> {
        return database.savedQueries
            .getEntryNotes { mangaId, title, sourceId, favorite, coverUrl, coverLastModified, text ->
                EntryNote(title, MangaCover(mangaId, sourceId, favorite, coverUrl, coverLastModified), text)
            }
            .subscribeToList()
    }

    override fun getBookmarkTypesAsFlow(): Flow<List<BookmarkType>> {
        return database.savedQueries.getBookmarkTypes(::BookmarkType).subscribeToList()
    }

    override suspend fun insertBookmarkType(name: String) {
        database.savedQueries.insertBookmarkType(name)
    }

    override suspend fun deleteBookmarkType(typeId: Long) {
        database.transaction {
            database.savedQueries.deleteBookmarkType(typeId)
            database.collectionQueries.deleteUnbookmarkedScenes()
        }
    }

    override suspend fun setBookmark(target: BookmarkTarget, typeIds: Set<Long>) {
        database.transaction {
            database.savedQueries.deleteBookmarks(target.mangaId, target.chapterNumber, target.sceneId)
            typeIds.forEach {
                database.savedQueries.insertBookmark(target.mangaId, target.chapterNumber, target.sceneId, it)
            }
            if (typeIds.isEmpty()) {
                database.collectionQueries.deleteItemFromAll(target.mangaId, target.chapterNumber, target.sceneId)
            }
            if (target.isChapter) {
                database.savedQueries.getChapterNumbers(target.mangaId).awaitAsList()
                    .filter { it.remote_number.toChapterNumber() == target.chapterNumber }
                    .forEach {
                        database.chapterQueries.update(
                            userRead = null,
                            userBookmark = typeIds.isNotEmpty(),
                            userLastPageRead = null,
                            stateDateFetch = null,
                            id = it.id,
                        )
                    }
            }
        }
    }

    override suspend fun setNote(mangaId: Long, chapterNumber: Double, text: String) {
        if (text.isEmpty()) {
            database.savedQueries.deleteNote(mangaId, chapterNumber)
        } else {
            database.savedQueries.upsertNote(mangaId, chapterNumber, text)
        }
    }

    override suspend fun addScreenshot(
        mangaId: Long,
        chapterNumber: Double,
        image: InputStream,
        position: PagePosition?,
    ): ChapterScreenshot {
        val fileName = imageStore.add(image)
        // Outside of a transaction, what listens to the images is told of the new one before it's there
        val id = database.transactionWithResult {
            database.savedQueries
                .insertScreenshot(
                    mangaId = mangaId,
                    chapterNumber = chapterNumber,
                    fileName = fileName,
                    page = position?.page?.toLong(),
                    pageOffset = position?.offset?.toDouble(),
                )
                .awaitAsOne()
        }
        return ChapterScreenshot(
            id = id,
            mangaId = mangaId,
            chapterNumber = chapterNumber,
            fileName = fileName,
            uri = imageStore.files.value?.get(fileName)?.toString(),
            position = position,
        )
    }

    override suspend fun setImageEdit(screenshotId: Long, edit: ImageEdit) {
        database.savedQueries.setImageEdit(
            cropLeft = edit.left.toDouble(),
            cropTop = edit.top.toDouble(),
            cropRight = edit.right.toDouble(),
            cropBottom = edit.bottom.toDouble(),
            isFlipped = edit.isFlipped,
            id = screenshotId,
        )
    }

    override suspend fun deleteScreenshot(screenshot: ChapterScreenshot) {
        database.savedQueries.deleteScreenshot(screenshot.id)
        imageStore.delete(screenshot.fileName)
    }
}
