package mihon.data.phonesync

import android.content.Context
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import mihon.data.saved.SavedImageStore
import mihon.domain.phonesync.model.Merged
import mihon.domain.phonesync.model.SyncData
import mihon.domain.phonesync.model.SyncEntry
import mihon.domain.phonesync.model.SyncRecord
import mihon.domain.phonesync.model.SyncTarget
import mihon.domain.phonesync.model.WireRecord
import mihon.domain.phonesync.model.entry
import mihon.domain.phonesync.model.normalizedChapter
import mihon.domain.phonesync.model.sha256
import mihon.domain.phonesync.model.toSyncRecord
import mihon.domain.phonesync.model.toWire
import mihon.domain.phonesync.repository.PhoneChange
import mihon.domain.phonesync.repository.PhoneSyncRepository
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import tachiyomi.data.Database
import tachiyomi.domain.chapter.model.toChapterNumber
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Instant

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class PhoneSyncRepositoryImpl(
    private val context: Context,
    private val database: Database,
    private val imageStore: SavedImageStore,
    private val json: Json,
) : PhoneSyncRepository {

    private val queries get() = database.syncQueries

    override suspend fun startTracking() {
        database.transaction {
            queries.deleteAllChanges()
            queries.deleteAllPending()
            queries.deleteAllNoteBases()
            queries.setCursor(0)
            noteEverything()
            queries.setRecording(true)
        }
    }

    override suspend fun noteEverything() {
        // A grouped query is only run by await()
        val _ = queries.noteEverything().await()
    }

    override suspend fun stopTracking() {
        database.transaction {
            queries.setRecording(false)
            queries.deleteAllChanges()
            queries.deleteAllPending()
            queries.deleteAllNoteBases()
            queries.setCursor(0)
        }
    }

    override suspend fun getCursor(): Long = queries.getState { cursor, _ -> cursor }.awaitAsOne()

    override suspend fun <T> withoutRecording(block: suspend () -> T): T {
        val wasRecording = isRecording()
        queries.setRecording(false)
        try {
            return block()
        } finally {
            queries.setRecording(wasRecording)
        }
    }

    override suspend fun getMangaIds(entries: Collection<SyncEntry>): Map<String, Long> {
        return entries.mapNotNull { entry ->
            queries.getEntryId(entry.sourceId, entry.url).awaitAsOneOrNull()?.let { entry.key to it }
        }
            .toMap()
    }

    override suspend fun store(
        records: List<SyncRecord>,
        cursor: Long?,
        hiddenMangaIds: Set<Long>,
        merge: (phone: SyncRecord?, pc: SyncRecord) -> Merged,
    ) {
        if (records.isEmpty() && cursor == null) return
        val deletedFiles = mutableListOf<String>()
        database.transaction {
            withoutRecording {
                val store = Store(hiddenMangaIds, merge, deletedFiles)
                records.sortedBy { KIND_ORDER.indexOf(it.data::class) }.forEach { store.store(it) }
                store.finish()
                cursor?.let { queries.setCursor(it) }
            }
        }
        deletedFiles.forEach { imageStore.delete(it) }
    }

    override suspend fun storeWaiting(
        receivedBefore: Long,
        hiddenMangaIds: Set<Long>,
        merge: (phone: SyncRecord?, pc: SyncRecord) -> Merged,
    ): Int {
        queries.deletePendingBefore(receivedBefore)
        val waiting = queries.getPending(PENDING_PROGRESS) { _, record, _ -> record }.awaitAsList()
        store(waiting.mapNotNull { decodePending(it) }, cursor = null, hiddenMangaIds, merge)
        return queries.getPending(PENDING_PROGRESS).awaitAsList().size
    }

    override suspend fun getChanges(hiddenMangaIds: Set<Long>): List<PhoneChange> {
        val reader = LocalReader()
        return queries.getChanges(::Outbox).awaitAsList().map { row ->
            val record = if (row.mangaId in hiddenMangaIds) null else reader.read(row)?.withNoteBase(row)
            PhoneChange(row.kind, row.mangaId, row.key, row.changedAt, record)
        }
    }

    override suspend fun markSent(changes: List<PhoneChange>) {
        database.transaction {
            changes.forEach { queries.deleteSentChange(it.kind, it.mangaId, it.key, it.changedAt) }
        }
    }

    override suspend fun prepareImages() {
        val files = imageStore.files.filterNotNull().first()
        val waiting = getWaitingImages()
        queries.getUnsentScreenshots().awaitAsList().forEach { screenshot ->
            val uri = files[screenshot.file_name] ?: return@forEach
            val sha256 = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().sha256() }
            } ?: return@forEach
            val entryKey = queries.getEntry(screenshot.manga_id, toEntry).awaitAsOneOrNull()?.key
            // Such as an image the PC got from a backup of this phone, which must not come twice
            val samePcImage = waiting.firstOrNull { it.sha256 == sha256 && it.entry.key == entryKey }
            database.transaction {
                queries.insertSyncImage(screenshot.id, samePcImage?.syncId ?: UUID.randomUUID().toString(), sha256)
                samePcImage?.let { queries.deletePending(PENDING_IMAGE, it.syncId) }
            }
        }
        // Received images whose file is already here for another image need no download
        val localHashes = getImageHashes().toSet()
        getWaitingImages().map { it.sha256 }.distinct().filter { it in localHashes }.forEach { sha256 ->
            readImage(sha256)?.let { storeImage(sha256, it) }
        }
    }

    override suspend fun getImageHashes(): List<String> = queries.getImageHashes().awaitAsList()

    override suspend fun readImage(sha256: String): ByteArray? {
        val name = queries.getFileNameByHash(sha256).awaitAsOneOrNull() ?: return null
        val uri = imageStore.files.filterNotNull().first()[name] ?: return null
        return withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
    }

    override suspend fun getWantedImages(): List<String> {
        val localHashes = getImageHashes().toSet()
        return getWaitingImages().map { it.sha256 }.distinct().filterNot { it in localHashes }
    }

    override suspend fun storeImage(sha256: String, bytes: ByteArray) {
        getWaitingImages().filter { it.sha256.equals(sha256, ignoreCase = true) }.forEach { image ->
            val mangaId = queries.getEntryId(image.entry.sourceId, image.entry.url).awaitAsOneOrNull() ?: return@forEach
            val fileName = imageStore.add(bytes.inputStream())
            database.transaction {
                withoutRecording {
                    val screenshotId = queries.insertScreenshot(
                        mangaId = mangaId,
                        chapterNumber = image.chapterNumber,
                        fileName = fileName,
                        page = image.page?.toLong(),
                        pageOffset = image.pageOffset,
                        cropLeft = image.cropLeft,
                        cropTop = image.cropTop,
                        cropRight = image.cropRight,
                        cropBottom = image.cropBottom,
                        isFlipped = image.isFlipped,
                    )
                        .awaitAsOne()
                    queries.insertSyncImage(screenshotId, image.syncId, image.sha256)
                    queries.deletePending(PENDING_IMAGE, image.syncId)
                }
            }
        }
    }

    private suspend fun isRecording(): Boolean = queries.getState { _, isRecording -> isRecording }.awaitAsOne()

    /** The PC's change number of the note as last received, which tells the PC what the phone's change was made from. */
    private suspend fun SyncRecord.withNoteBase(row: Outbox): SyncRecord {
        if (row.kind != KIND_NOTE) return this
        val base = queries.getNoteBase(row.mangaId, row.key.toDouble().normalizedChapter()).awaitAsOneOrNull()
        return copy(pcChange = base ?: 0)
    }

    private fun encodePending(record: SyncRecord): String = json.encodeToString(record.toWire())

    private fun decodePending(text: String): SyncRecord? = json.decodeFromString<WireRecord>(text).toSyncRecord()

    private suspend fun getWaitingImages(): List<SyncData.Image> {
        return queries.getPending(PENDING_IMAGE) { _, record, _ -> record }.awaitAsList()
            .mapNotNull { decodePending(it)?.data as? SyncData.Image }
    }

    /** Stores the records of one call of [store], inside its transaction. */
    private inner class Store(
        private val hiddenMangaIds: Set<Long>,
        private val merge: (phone: SyncRecord?, pc: SyncRecord) -> Merged,
        private val deletedFiles: MutableList<String>,
    ) {
        private val reader = LocalReader()
        private var outbox: Map<String, Outbox>? = null
        private val categoryOrders = mutableMapOf<Long, Int>()
        private val collectionOrders = mutableMapOf<Long, Int>()

        suspend fun store(pc: SyncRecord) {
            val data = pc.data
            val mangaId = data.entry?.let { entry ->
                queries.getEntryId(entry.sourceId, entry.url).awaitAsOneOrNull() ?: return
            } ?: NO_ENTRY
            if (mangaId in hiddenMangaIds || reader.isPrivateCategory(data)) return

            val change = getOutbox()[identity(data, mangaId)] ?: keptByNewerItems(pc)
            val phone = change?.let { reader.read(it) }
            val merged = merge(phone, pc)
            if (merged.storeOnPhone) write(merged.record, mangaId)
            if (data is SyncData.Note && pc.pcChange > 0) {
                queries.setNoteBase(mangaId, data.chapterNumber.normalizedChapter(), pc.pcChange)
            }
            when {
                change == null -> {}
                merged.sendToPc -> queries.noteChange(change.kind, change.mangaId, change.key, merged.record.updatedAt)
                else -> queries.deleteChange(change.kind, change.mangaId, change.key)
            }
        }

        /**
         * A category or collection the PC deleted comes back when the phone added to it later. Its items' change then
         * stands for it, so the merge keeps it when that change is newer.
         */
        private suspend fun keptByNewerItems(pc: SyncRecord): Outbox? {
            if (!pc.deleted) return null
            val (name, itemKind, kind) = when (val data = pc.data) {
                is SyncData.Category -> Triple(reader.getCategory(data.name)?.name, KIND_ENTRY_CATEGORY, KIND_CATEGORY)
                is SyncData.Collection -> Triple(
                    reader.findCollection(data.name)?.name,
                    KIND_COLLECTION_ITEM,
                    KIND_COLLECTION,
                )
                else -> return null
            }
            name ?: return null
            val newestItemChange = getOutbox().values
                .filter { it.kind == itemKind && it.itemParent() == name }
                .maxOfOrNull { it.changedAt }
                ?: return null
            return Outbox(kind, NO_ENTRY, name, newestItemChange)
        }

        /** Orders categories and collections once, since each order is unique. */
        suspend fun finish() {
            if (categoryOrders.isNotEmpty()) {
                val categories = queries.getCategories().awaitAsList()
                val ordered = categories.sortedWith(
                    compareBy({ categoryOrders[it.id] ?: it.order.toInt() }, { it.id !in categoryOrders }),
                )
                // Moved out of the way first, since no two categories can have the same order meanwhile
                ordered.forEachIndexed { index, it ->
                    queries.setCategoryOrder((REORDER_OFFSET + index).toLong(), it.id)
                }
                ordered.forEachIndexed { index, it -> queries.setCategoryOrder(index.toLong(), it.id) }
            }
            if (collectionOrders.isNotEmpty()) {
                val collections = queries.getCollections(::LocalCollection).awaitAsList().withIndex()
                val byOrder = compareBy<IndexedValue<LocalCollection>> { collectionOrders[it.value.id] ?: it.index }
                val ordered = collections.sortedWith(byOrder.thenBy { it.value.id !in collectionOrders })
                ordered.forEachIndexed { index, it -> database.collectionQueries.setSort(index.toLong(), it.value.id) }
            }
        }

        private suspend fun getOutbox(): Map<String, Outbox> {
            outbox?.let { return it }
            val rows = queries.getChanges(::Outbox).awaitAsList()
            return rows.mapNotNull { row -> reader.identity(row)?.let { it to row } }.toMap().also { outbox = it }
        }

        private suspend fun write(record: SyncRecord, mangaId: Long) {
            when (val data = record.data) {
                is SyncData.Library -> {
                    val favoriteAt = if (data.inLibrary) Instant.fromEpochMilliseconds(data.addedAt ?: now()) else null
                    queries.setFavorite(favoriteAt, mangaId)
                }
                is SyncData.Category -> writeCategory(data, record.deleted)
                is SyncData.EntryCategory -> {
                    val categoryId = if (record.deleted) {
                        reader.getCategory(data.category)?.id ?: return
                    } else {
                        // A category deleted here comes back when the PC added an entry to it later
                        reader.getCategory(data.category)?.id ?: insertCategory(data.category)
                    }
                    if (record.deleted) {
                        queries.deleteEntryCategory(mangaId, categoryId)
                    } else {
                        queries.insertEntryCategory(mangaId, categoryId)
                    }
                }
                is SyncData.Progress -> writeProgress(record, data, mangaId)
                is SyncData.BookmarkType -> {
                    val typeId = queries.getBookmarkTypeId(data.name).awaitAsOneOrNull()
                    when {
                        !record.deleted -> database.savedQueries.insertBookmarkType(data.name)
                        typeId != null && typeId != BookmarkType.FAVORITE_ID -> {
                            database.savedQueries.deleteBookmarkType(typeId)
                            database.collectionQueries.deleteUnbookmarkedScenes()
                        }
                    }
                }
                is SyncData.Bookmark -> writeBookmark(data, record.deleted, mangaId)
                is SyncData.Note -> {
                    val chapterNumber = data.chapterNumber.normalizedChapter()
                    if (record.deleted || data.text.isEmpty()) {
                        database.savedQueries.deleteNote(mangaId, chapterNumber)
                    } else {
                        database.savedQueries.upsertNote(mangaId, chapterNumber, data.text)
                    }
                }
                is SyncData.Collection -> writeCollection(data, record.deleted)
                is SyncData.CollectionItem -> {
                    val chapterNumber = data.target.chapterNumber.normalizedChapter()
                    val existingId = reader.findCollection(data.collection)?.id
                    if (existingId == null && record.deleted) return
                    val collectionId = existingId ?: database.collectionQueries.insert(data.collection).awaitAsOne()
                    if (record.deleted) {
                        database.collectionQueries.deleteItem(collectionId, mangaId, chapterNumber, data.target.sceneId)
                    } else {
                        database.collectionQueries.insertItem(collectionId, mangaId, chapterNumber, data.target.sceneId)
                    }
                }
                is SyncData.Image -> writeImage(record, data, mangaId)
                is SyncData.Match -> writeMatch(record, data, mangaId)
            }
        }

        private suspend fun writeCategory(data: SyncData.Category, deleted: Boolean) {
            val category = reader.getCategory(data.name)
            if (deleted) {
                category?.let {
                    queries.deleteCategory(it.id)
                    reader.forgetCategories()
                }
                return
            }
            val id = category?.id ?: insertCategory(data.name)
            categoryOrders[id] = data.order
        }

        private suspend fun insertCategory(name: String): Long {
            return queries.insertCategory(name).awaitAsOne().also { reader.forgetCategories() }
        }

        private suspend fun writeProgress(record: SyncRecord, data: SyncData.Progress, mangaId: Long) {
            val pendingKey = "${data.entry.key}|${data.chapterUrl}"
            val chapters = queries.getChapters(mangaId).awaitAsList()
            val number = data.chapterNumber.normalizedChapter()
            // A source can change a chapter's url, while its number stays
            val matching = chapters.filter { it.remote_url == data.chapterUrl }
                .ifEmpty {
                    chapters.filter {
                        number >= 0 &&
                            it.remote_number.toChapterNumber().normalizedChapter() == number
                    }
                }
            if (matching.isEmpty()) {
                queries.upsertPending(PENDING_PROGRESS, pendingKey, encodePending(record), now())
                return
            }
            matching.forEach { chapter ->
                // The same rules as a merge, since a chapter found by its number has its change noted by another url
                val read = data.read || chapter.user_read
                val lastPageRead = if (read) 0 else maxOf(data.lastPageRead, chapter.user_last_page_read)
                queries.setChapterProgress(read, lastPageRead, chapter.id)
                val readAt = data.lastReadAt?.let(Instant::fromEpochMilliseconds)
                if (readAt != null && (chapter.read_at == null || chapter.read_at < readAt)) {
                    queries.setReadAt(mangaId, chapter.id, readAt)
                }
            }
            queries.deletePending(PENDING_PROGRESS, pendingKey)
        }

        private suspend fun writeBookmark(data: SyncData.Bookmark, deleted: Boolean, mangaId: Long) {
            val chapterNumber = data.target.chapterNumber.normalizedChapter()
            val sceneId = data.target.sceneId
            val typeId = queries.getBookmarkTypeId(data.type).awaitAsOneOrNull()
                ?: if (deleted) {
                    return
                } else {
                    database.savedQueries.insertBookmarkType(data.type)
                    queries.getBookmarkTypeId(data.type).awaitAsOne()
                }
            if (deleted) {
                queries.deleteBookmark(mangaId, chapterNumber, sceneId, typeId)
            } else {
                database.savedQueries.insertBookmark(mangaId, chapterNumber, sceneId, typeId)
            }

            // What setting a bookmark in the app also does
            val typeIds = queries.getBookmarkTypeIds(mangaId, chapterNumber, sceneId).awaitAsList()
            if (typeIds.isEmpty()) database.collectionQueries.deleteItemFromAll(mangaId, chapterNumber, sceneId)
            if (sceneId == BookmarkTarget.CHAPTER) {
                database.savedQueries.getChapterNumbers(mangaId).awaitAsList()
                    .filter { it.remote_number.toChapterNumber().normalizedChapter() == chapterNumber }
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

        private suspend fun writeCollection(data: SyncData.Collection, deleted: Boolean) {
            val existingId = reader.findCollection(data.name)?.id
            if (deleted) {
                existingId?.let { database.collectionQueries.delete(it) }
                return
            }
            val id = existingId ?: database.collectionQueries.insert(data.name).awaitAsOne()
            collectionOrders[id] = data.order
            data.items.forEachIndexed { index, target ->
                val mangaId = queries.getEntryId(target.entry.sourceId, target.entry.url).awaitAsOneOrNull()
                    ?: return@forEachIndexed
                database.collectionQueries.setItemSort(
                    index.toLong(),
                    id,
                    mangaId,
                    target.chapterNumber.normalizedChapter(),
                    target.sceneId,
                )
            }
        }

        private suspend fun writeImage(record: SyncRecord, data: SyncData.Image, mangaId: Long) {
            val screenshotId = queries.getScreenshotIdBySyncId(data.syncId).awaitAsOneOrNull()
            if (record.deleted) {
                queries.deletePending(PENDING_IMAGE, data.syncId)
                screenshotId ?: return
                val fileName = queries.getScreenshot(screenshotId).awaitAsOneOrNull()?.file_name
                database.savedQueries.deleteScreenshot(screenshotId)
                if (fileName != null) deletedFiles += fileName
                return
            }
            if (screenshotId == null) {
                // Added once its file came
                queries.upsertPending(PENDING_IMAGE, data.syncId, encodePending(record), now())
                return
            }
            queries.updateScreenshot(
                chapterNumber = data.chapterNumber,
                page = data.page?.toLong(),
                pageOffset = data.pageOffset,
                cropLeft = data.cropLeft,
                cropTop = data.cropTop,
                cropRight = data.cropRight,
                cropBottom = data.cropBottom,
                isFlipped = data.isFlipped,
                id = screenshotId,
            )
        }

        private suspend fun writeMatch(record: SyncRecord, data: SyncData.Match, mangaId: Long) {
            val seriesId = data.seriesId
            if (seriesId == null) {
                queries.deleteMatch(mangaId)
                return
            }
            // What the phone fetched for the same series stays, so no Pornhwa Database requests are needed
            val stored = database.series_detailsQueries
                .getByMangaId(mangaId) { storedSeriesId, slug, title, hasGallery, characters, scenes, _ ->
                    StoredMatch(storedSeriesId, slug, title, hasGallery, characters, scenes)
                }
                .awaitAsOneOrNull()
                ?.takeIf { it.seriesId == seriesId }
            database.series_detailsQueries.upsert(
                mangaId = mangaId,
                seriesId = seriesId,
                slug = stored?.slug?.ifEmpty { null } ?: data.slug,
                title = stored?.title?.ifEmpty { null } ?: data.title,
                // The PC doesn't know whether a series has a gallery
                hasGallery = stored?.hasGallery == true,
                characters = stored?.characters?.ifEmpty { null } ?: data.characters,
                scenes = stored?.scenes?.ifEmpty { null } ?: data.scenes,
                fetchedAt = Instant.fromEpochMilliseconds(record.updatedAt),
            )
        }
    }

    /** Reads what the phone has now, as it is sent. */
    private inner class LocalReader {
        private val entries = mutableMapOf<Long, SyncEntry?>()
        private var categories: List<LocalCategory>? = null

        suspend fun read(row: Outbox): SyncRecord? {
            if (row.mangaId == NO_ENTRY) return readGlobal(row)
            // The entry is gone from the phone, which isn't something the user removed
            val entry = getEntry(row.mangaId) ?: return null
            return readOfEntry(row, entry)
        }

        private suspend fun readGlobal(row: Outbox): SyncRecord? {
            val time = row.changedAt
            return when (row.kind) {
                KIND_CATEGORY -> {
                    val categories = getCategories()
                    if (categories.any { it.name == row.key && it.isPrivate }) return null
                    val index = categories.filterNot { it.isPrivate }.indexOfFirst { it.name == row.key }
                    if (index == -1) {
                        SyncRecord(SyncData.Category(row.key, 0), time, deleted = true)
                    } else {
                        SyncRecord(SyncData.Category(row.key, index), time)
                    }
                }
                KIND_BOOKMARK_TYPE -> {
                    val exists = queries.getBookmarkTypeId(row.key).awaitAsOneOrNull() != null
                    SyncRecord(SyncData.BookmarkType(row.key), time, deleted = !exists)
                }
                KIND_COLLECTION -> {
                    val collections = queries.getCollections(::LocalCollection).awaitAsList()
                    val index = collections.indexOfFirst { it.name == row.key }
                    if (index == -1) {
                        SyncRecord(SyncData.Collection(row.key, 0, emptyList()), time, deleted = true)
                    } else {
                        val items = queries.getCollectionItems(collections[index].id).awaitAsList().map {
                            SyncTarget(
                                SyncEntry(it.source_id, it.remote_url, it.remote_title),
                                it.chapter_number.normalizedChapter(),
                                it.scene_id,
                            )
                        }
                        SyncRecord(SyncData.Collection(row.key, index, items), time)
                    }
                }
                else -> null
            }
        }

        private suspend fun readOfEntry(row: Outbox, entry: SyncEntry): SyncRecord? {
            val time = row.changedAt
            return when (row.kind) {
                KIND_LIBRARY -> {
                    val favoriteAt = queries.getEntry(row.mangaId).awaitAsOneOrNull()?.user_favorite_at
                    SyncRecord(SyncData.Library(entry, favoriteAt != null, favoriteAt?.toEpochMilliseconds()), time)
                }
                KIND_ENTRY_CATEGORY -> {
                    val category = getCategories().find { it.name == row.key }
                    if (category?.isPrivate == true) return null
                    val isIn = category != null &&
                        category.id in queries.getEntryCategoryIds(row.mangaId).awaitAsList()
                    SyncRecord(SyncData.EntryCategory(entry, row.key), time, deleted = !isIn)
                }
                KIND_PROGRESS -> {
                    // A chapter the source removed isn't sent, since the PC may still have it
                    val chapter = queries.getChapters(row.mangaId).awaitAsList().find { it.remote_url == row.key }
                        ?: return null
                    val data = SyncData.Progress(
                        entry = entry,
                        chapterUrl = chapter.remote_url,
                        chapterNumber = chapter.remote_number.toChapterNumber().normalizedChapter(),
                        read = chapter.user_read,
                        lastPageRead = chapter.user_last_page_read,
                        lastReadAt = chapter.read_at?.toEpochMilliseconds(),
                    )
                    SyncRecord(data, time)
                }
                KIND_BOOKMARK -> {
                    val (chapter, scene, type) = row.key.split('|', limit = 3)
                    val chapterNumber = chapter.toDouble()
                    val target = SyncTarget(entry, chapterNumber.normalizedChapter(), scene.toLong())
                    val typeId = queries.getBookmarkTypeId(type).awaitAsOneOrNull()
                    val exists = typeId != null &&
                        queries.hasBookmark(row.mangaId, chapterNumber, scene.toLong(), typeId).awaitAsOne()
                    SyncRecord(SyncData.Bookmark(target, type), time, deleted = !exists)
                }
                KIND_NOTE -> {
                    val chapterNumber = row.key.toDouble()
                    val text = queries.getNote(row.mangaId, chapterNumber).awaitAsOneOrNull()
                    val data = SyncData.Note(entry, chapterNumber.normalizedChapter(), text.orEmpty())
                    SyncRecord(data, time, deleted = text.isNullOrEmpty())
                }
                KIND_COLLECTION_ITEM -> {
                    // The collection's name can hold the separator, the numbers can't
                    val sceneId = row.key.substringAfterLast('|').toLong()
                    val nameAndChapter = row.key.substringBeforeLast('|')
                    val chapterNumber = nameAndChapter.substringAfterLast('|').toDouble()
                    val name = nameAndChapter.substringBeforeLast('|')
                    val target = SyncTarget(entry, chapterNumber.normalizedChapter(), sceneId)
                    val collectionId = findCollection(name)?.id
                    val exists = collectionId != null &&
                        queries.hasCollectionItem(collectionId, row.mangaId, chapterNumber, sceneId).awaitAsOne()
                    SyncRecord(SyncData.CollectionItem(name, target), time, deleted = !exists)
                }
                KIND_IMAGE -> readImage(row, entry)
                KIND_MATCH -> {
                    val match = database.series_detailsQueries
                        .getByMangaId(row.mangaId) { seriesId, slug, title, _, characters, scenes, _ ->
                            SyncData.Match(entry, seriesId, slug, title, characters, scenes)
                        }
                        .awaitAsOneOrNull()
                    SyncRecord(match ?: SyncData.Match(entry, seriesId = null), time)
                }
                else -> null
            }
        }

        private suspend fun readImage(row: Outbox, entry: SyncEntry): SyncRecord? {
            if (row.key.startsWith(DELETED_IMAGE_PREFIX)) {
                val syncId = row.key.removePrefix(DELETED_IMAGE_PREFIX)
                val data = SyncData.Image(syncId, entry, -2.0, null, null, 0.0, 0.0, 1.0, 1.0, false, "", "")
                return SyncRecord(data, row.changedAt, deleted = true)
            }
            // Images that were never sent have no sync id, and a deleted one needs nothing sent
            val screenshot = queries.getScreenshot(row.key.toLong()).awaitAsOneOrNull() ?: return null
            val data = SyncData.Image(
                syncId = screenshot.sync_id ?: return null,
                entry = entry,
                chapterNumber = screenshot.chapter_number,
                page = screenshot.page?.toInt(),
                pageOffset = screenshot.page_offset,
                cropLeft = screenshot.crop_left,
                cropTop = screenshot.crop_top,
                cropRight = screenshot.crop_right,
                cropBottom = screenshot.crop_bottom,
                isFlipped = screenshot.is_flipped,
                sha256 = screenshot.sha256 ?: return null,
                fileType = screenshot.file_name.substringAfterLast('.', "").lowercase(),
            )
            return SyncRecord(data, row.changedAt)
        }

        /** What makes a noted change the same record as one of the PC's, whatever case or number format it has. */
        suspend fun identity(row: Outbox): String? {
            val key = when (row.kind) {
                KIND_CATEGORY, KIND_ENTRY_CATEGORY, KIND_BOOKMARK_TYPE, KIND_COLLECTION -> row.key.lowercase()
                KIND_BOOKMARK -> {
                    val (chapter, scene, type) = row.key.split('|', limit = 3)
                    "${chapter.toDouble().normalizedChapter()}|$scene|${type.lowercase()}"
                }
                KIND_NOTE -> row.key.toDouble().normalizedChapter().toString()
                KIND_COLLECTION_ITEM -> {
                    val sceneId = row.key.substringAfterLast('|')
                    val nameAndChapter = row.key.substringBeforeLast('|')
                    val chapterNumber = nameAndChapter.substringAfterLast('|').toDouble().normalizedChapter()
                    val name = nameAndChapter.substringBeforeLast('|').lowercase()
                    "$name|$chapterNumber|$sceneId"
                }
                KIND_IMAGE -> if (row.key.startsWith(DELETED_IMAGE_PREFIX)) {
                    row.key.removePrefix(DELETED_IMAGE_PREFIX)
                } else {
                    queries.getScreenshot(row.key.toLong()).awaitAsOneOrNull()?.sync_id ?: return null
                }
                else -> row.key
            }
            return "${row.kind}|${row.mangaId}|$key"
        }

        suspend fun getCategory(name: String): LocalCategory? = getCategories().find {
            it.name.equals(name, ignoreCase = true)
        }

        fun forgetCategories() {
            categories = null
        }

        suspend fun isPrivateCategory(data: SyncData): Boolean {
            val name = when (data) {
                is SyncData.Category -> data.name
                is SyncData.EntryCategory -> data.category
                else -> return false
            }
            return getCategory(name)?.isPrivate == true
        }

        suspend fun findCollection(name: String): LocalCollection? {
            return queries.getCollections(::LocalCollection).awaitAsList()
                .find { it.name.equals(name, ignoreCase = true) }
        }

        private suspend fun getEntry(mangaId: Long): SyncEntry? {
            return entries.getOrPut(mangaId) { queries.getEntry(mangaId, toEntry).awaitAsOneOrNull() }
        }

        private suspend fun getCategories(): List<LocalCategory> {
            categories?.let { return it }
            return queries.getCategories { id, name, order, isPrivate -> LocalCategory(id, name, order, isPrivate) }
                .awaitAsList()
                .also { categories = it }
        }
    }

    /** The same identity as [LocalReader.identity], for a record of the PC. */
    private fun identity(data: SyncData, mangaId: Long): String {
        val key = when (data) {
            is SyncData.Library, is SyncData.Match -> ""
            is SyncData.Category -> data.name.lowercase()
            is SyncData.EntryCategory -> data.category.lowercase()
            is SyncData.Progress -> data.chapterUrl
            is SyncData.BookmarkType -> data.name.lowercase()
            is SyncData.Bookmark -> {
                "${data.target.chapterNumber.normalizedChapter()}|${data.target.sceneId}|${data.type.lowercase()}"
            }
            is SyncData.Note -> data.chapterNumber.normalizedChapter().toString()
            is SyncData.Collection -> data.name.lowercase()
            is SyncData.CollectionItem -> {
                "${data.collection.lowercase()}|${data.target.chapterNumber.normalizedChapter()}|${data.target.sceneId}"
            }
            is SyncData.Image -> data.syncId
        }
        return "${data.outboxKind}|$mangaId|$key"
    }

    private val SyncData.outboxKind: String
        get() = when (this) {
            is SyncData.Library -> KIND_LIBRARY
            is SyncData.Category -> KIND_CATEGORY
            is SyncData.EntryCategory -> KIND_ENTRY_CATEGORY
            is SyncData.Progress -> KIND_PROGRESS
            is SyncData.BookmarkType -> KIND_BOOKMARK_TYPE
            is SyncData.Bookmark -> KIND_BOOKMARK
            is SyncData.Note -> KIND_NOTE
            is SyncData.Collection -> KIND_COLLECTION
            is SyncData.CollectionItem -> KIND_COLLECTION_ITEM
            is SyncData.Image -> KIND_IMAGE
            is SyncData.Match -> KIND_MATCH
        }

    private fun now(): Long = Clock.System.now().toEpochMilliseconds()

    private data class Outbox(val kind: String, val mangaId: Long, val key: String, val changedAt: Long) {
        /** The category or collection an entry's row is in. */
        fun itemParent(): String = when (kind) {
            KIND_COLLECTION_ITEM -> key.substringBeforeLast('|').substringBeforeLast('|')
            else -> key
        }
    }

    private data class LocalCategory(val id: Long, val name: String, val order: Long, val isPrivate: Boolean)

    private data class LocalCollection(val id: Long, val name: String)

    private data class StoredMatch(
        val seriesId: Long,
        val slug: String,
        val title: String,
        val hasGallery: Boolean,
        val characters: List<SeriesCharacter>,
        val scenes: List<SeriesScene>,
    )

    companion object {
        // As the triggers of sync.sq note them
        private const val KIND_LIBRARY = "library"
        private const val KIND_CATEGORY = "category"
        private const val KIND_ENTRY_CATEGORY = "entry_category"
        private const val KIND_PROGRESS = "progress"
        private const val KIND_BOOKMARK_TYPE = "bookmark_type"
        private const val KIND_BOOKMARK = "bookmark"
        private const val KIND_NOTE = "note"
        private const val KIND_COLLECTION = "collection"
        private const val KIND_COLLECTION_ITEM = "collection_item"
        private const val KIND_IMAGE = "image"
        private const val KIND_MATCH = "match"
        private const val DELETED_IMAGE_PREFIX = "sync:"

        private const val PENDING_PROGRESS = "progress"
        private const val PENDING_IMAGE = "image"

        private const val NO_ENTRY = 0L
        private const val REORDER_OFFSET = 1_000_000

        /**
         * Types before bookmarks and bookmarks before collections, since collections hold bookmarks. Items come before
         * their collection, whose order puts them in place.
         */
        private val KIND_ORDER = listOf(
            SyncData.Library::class,
            SyncData.Category::class,
            SyncData.EntryCategory::class,
            SyncData.BookmarkType::class,
            SyncData.Bookmark::class,
            SyncData.CollectionItem::class,
            SyncData.Collection::class,
            SyncData.Note::class,
            SyncData.Progress::class,
            SyncData.Image::class,
            SyncData.Match::class,
        )
    }
}

private val toEntry = { _: Long, sourceId: Long, url: String, title: String, _: Instant? ->
    SyncEntry(sourceId, url, title)
}
