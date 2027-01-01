package mihon.domain.phonesync.model

import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesScene
import kotlin.math.roundToLong

/**
 * An entry as both apps know it, since ids differ between devices. The title only names it in messages, and sources
 * rename entries, so it doesn't make two entries differ.
 */
data class SyncEntry(
    val sourceId: Long,
    val url: String,
    val title: String,
) {
    val key: String
        get() = "$sourceId|$url"

    override fun equals(other: Any?): Boolean = other is SyncEntry && sourceId == other.sourceId && url == other.url

    override fun hashCode(): Int = key.hashCode()
}

/** A chapter, or a scene that starts in it, of an entry. Scene 0 is the chapter itself. */
data class SyncTarget(
    val entry: SyncEntry,
    val chapterNumber: Double,
    val sceneId: Long,
) {
    val key: String
        get() = "${entry.key}|${chapterNumber.normalizedChapter()}|$sceneId"
}

/**
 * One record as the phone and the PC exchange it.
 *
 * @param updatedAt when it was last changed, in milliseconds since the epoch.
 * @param deleted whether it was removed. It is sent so the other side removes it too.
 * @param pcChange the PC's change number of the version this one is, or was made from; 0 when there is none. The PC
 * tells by it whether a note was changed on both sides.
 */
data class SyncRecord(
    val data: SyncData,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val pcChange: Long = 0,
) {
    /** Whether both hold the same, whenever it was changed. */
    fun isSameAs(other: SyncRecord): Boolean = data == other.data && deleted == other.deleted
}

/** What a record holds. Records of one kind with the same [key] are the same record on both sides. */
sealed interface SyncData {

    val key: String

    data class Library(
        val entry: SyncEntry,
        val inLibrary: Boolean,
        val addedAt: Long?,
    ) : SyncData {
        override val key: String
            get() = "library|${entry.key}"
    }

    /** @param order the position among the categories that are synced, from 0. */
    data class Category(
        val name: String,
        val order: Int,
    ) : SyncData {
        override val key: String
            get() = "category|${name.lowercase()}"
    }

    data class EntryCategory(
        val entry: SyncEntry,
        val category: String,
    ) : SyncData {
        override val key: String
            get() = "entryCategory|${entry.key}|${category.lowercase()}"
    }

    data class Progress(
        val entry: SyncEntry,
        val chapterUrl: String,
        val chapterNumber: Double,
        val read: Boolean,
        val lastPageRead: Int,
        val lastReadAt: Long?,
    ) : SyncData {
        override val key: String
            get() = "progress|${entry.key}|$chapterUrl"
    }

    /** The favorite is the type with the empty name. */
    data class BookmarkType(
        val name: String,
    ) : SyncData {
        override val key: String
            get() = "bookmarkType|${name.lowercase()}"
    }

    data class Bookmark(
        val target: SyncTarget,
        val type: String,
    ) : SyncData {
        override val key: String
            get() = "bookmark|${target.key}|${type.lowercase()}"
    }

    data class Note(
        val entry: SyncEntry,
        val chapterNumber: Double,
        val text: String,
    ) : SyncData {
        override val key: String
            get() = "note|${entry.key}|${chapterNumber.normalizedChapter()}"
    }

    /**
     * The items are in the user's order, which is one value: the newest order wins as a whole.
     *
     * @param order the position among the collections, from 0.
     */
    data class Collection(
        val name: String,
        val order: Int,
        val items: List<SyncTarget>,
    ) : SyncData {
        override val key: String
            get() = "collection|${name.lowercase()}"
    }

    data class CollectionItem(
        val collection: String,
        val target: SyncTarget,
    ) : SyncData {
        override val key: String
            get() = "collectionItem|${collection.lowercase()}|${target.key}"
    }

    /**
     * A saved image, whose file travels apart and is found by [sha256].
     *
     * @param chapterNumber -2 for an image that belongs to no chapter.
     * @param fileType the file's extension, such as `png`.
     */
    data class Image(
        val syncId: String,
        val entry: SyncEntry,
        val chapterNumber: Double,
        val page: Int?,
        val pageOffset: Double?,
        val cropLeft: Double,
        val cropTop: Double,
        val cropRight: Double,
        val cropBottom: Double,
        val isFlipped: Boolean,
        val sha256: String,
        val fileType: String,
    ) : SyncData {
        override val key: String
            get() = "image|$syncId"
    }

    /**
     * The Pornhwa Database series of an entry, where no [seriesId] means the user removed the match. The stored
     * details travel along, so the other side needs no Pornhwa Database requests, but they don't count as a change.
     */
    data class Match(
        val entry: SyncEntry,
        val seriesId: Long?,
        val slug: String = "",
        val title: String = "",
        val characters: List<SeriesCharacter> = emptyList(),
        val scenes: List<SeriesScene> = emptyList(),
    ) : SyncData {
        override val key: String
            get() = "match|${entry.key}"

        val hasDetails: Boolean
            get() = seriesId != null && slug.isNotEmpty()
    }
}

/** The entry a record belongs to, if any. */
val SyncData.entry: SyncEntry?
    get() = when (this) {
        is SyncData.Library -> entry
        is SyncData.EntryCategory -> entry
        is SyncData.Progress -> entry
        is SyncData.Bookmark -> target.entry
        is SyncData.Note -> entry
        is SyncData.CollectionItem -> target.entry
        is SyncData.Image -> entry
        is SyncData.Match -> entry
        is SyncData.Category, is SyncData.BookmarkType, is SyncData.Collection -> null
    }

val SyncData.kind: SyncKind
    get() = when (this) {
        is SyncData.Library -> SyncKind.LIBRARY
        is SyncData.Category -> SyncKind.CATEGORY
        is SyncData.EntryCategory -> SyncKind.CATEGORY_ENTRY
        is SyncData.Progress -> SyncKind.PROGRESS
        is SyncData.BookmarkType -> SyncKind.BOOKMARK_TYPE
        is SyncData.Bookmark -> SyncKind.BOOKMARK
        is SyncData.Note -> SyncKind.NOTE
        is SyncData.Collection -> SyncKind.COLLECTION
        is SyncData.CollectionItem -> SyncKind.COLLECTION_ITEM
        is SyncData.Image -> SyncKind.IMAGE
        is SyncData.Match -> SyncKind.MATCH
    }

/** Chapter numbers are compared to 4 decimals on both sides, like the PC's normalizeChapterNumber. */
fun Double.normalizedChapter(): Double = (this * CHAPTER_PRECISION).roundToLong() / CHAPTER_PRECISION

private const val CHAPTER_PRECISION = 10_000.0
