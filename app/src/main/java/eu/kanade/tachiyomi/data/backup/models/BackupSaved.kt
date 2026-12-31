package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.ImageEdit
import mihon.domain.saved.model.PagePosition
import mihon.domain.saved.model.SavedData
import tachiyomi.domain.backup.model.RestoredBookmark
import tachiyomi.domain.backup.model.RestoredImage

@Serializable
data class BackupBookmarkType(
    @ProtoNumber(1) val id: Long,
    @ProtoNumber(2) val name: String = "",
)

@Serializable
data class BackupCollection(
    @ProtoNumber(1) val name: String,
    @ProtoNumber(2) val items: List<BackupCollectionItem> = emptyList(),
)

@Serializable
data class BackupCollectionItem(
    @ProtoNumber(1) val source: Long,
    @ProtoNumber(2) val url: String,
    @ProtoNumber(3) val chapterNumber: Double,
    @ProtoNumber(4) val sceneId: Long = BookmarkTarget.CHAPTER,
)

/** What the user saved for the chapters of an entry. */
@Serializable
data class BackupSaved(
    @ProtoNumber(1) val bookmarks: List<BackupBookmark> = emptyList(),
    @ProtoNumber(2) val notes: List<BackupChapterNote> = emptyList(),
    @ProtoNumber(3) val images: List<BackupImage> = emptyList(),
)

@Serializable
data class BackupBookmark(
    @ProtoNumber(1) val chapterNumber: Double,
    @ProtoNumber(2) val sceneId: Long = BookmarkTarget.CHAPTER,
    @ProtoNumber(3) val typeIds: List<Long> = emptyList(),
) {
    /** @param typeIdsByBackupId The bookmark types that the ones in the backup were restored as. */
    fun toRestoredBookmark(typeIdsByBackupId: Map<Long, Long>) = RestoredBookmark(
        chapterNumber = chapterNumber,
        sceneId = sceneId,
        typeIds = typeIds.mapNotNull(typeIdsByBackupId::get).toSet(),
    )
}

@Serializable
data class BackupChapterNote(
    @ProtoNumber(1) val chapterNumber: Double,
    @ProtoNumber(2) val text: String,
)

/** Where an image belongs. The image itself is in the images folder of the user's storage location. */
@Serializable
data class BackupImage(
    @ProtoNumber(1) val fileName: String,
    @ProtoNumber(2) val chapterNumber: Double,
    @ProtoNumber(3) val page: Int? = null,
    @ProtoNumber(4) val pageOffset: Float = 0f,
    @ProtoNumber(5) val cropLeft: Float = 0f,
    @ProtoNumber(6) val cropTop: Float = 0f,
    @ProtoNumber(7) val cropRight: Float = 1f,
    @ProtoNumber(8) val cropBottom: Float = 1f,
    @ProtoNumber(9) val isFlipped: Boolean = false,
) {
    fun toRestoredImage() = RestoredImage(
        fileName = fileName,
        chapterNumber = chapterNumber,
        position = page?.let { PagePosition(it, pageOffset) },
        edit = ImageEdit(cropLeft, cropTop, cropRight, cropBottom, isFlipped),
    )
}

fun SavedData.toBackupSaved() = BackupSaved(
    bookmarks = bookmarks.map { (target, typeIds) ->
        BackupBookmark(target.chapterNumber, target.sceneId, typeIds.toList())
    },
    notes = notes.map { (chapterNumber, text) -> BackupChapterNote(chapterNumber, text) },
    images = screenshots.values.flatten().sortedBy { it.id }.map {
        BackupImage(
            fileName = it.fileName,
            chapterNumber = it.chapterNumber,
            page = it.position?.page,
            pageOffset = it.position?.offset ?: 0f,
            cropLeft = it.edit.left,
            cropTop = it.edit.top,
            cropRight = it.edit.right,
            cropBottom = it.edit.bottom,
            isFlipped = it.edit.isFlipped,
        )
    },
)
