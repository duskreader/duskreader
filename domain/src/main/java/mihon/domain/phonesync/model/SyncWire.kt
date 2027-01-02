package mihon.domain.phonesync.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesScene

/** What is synced, by the wire names of Duskreader PC's sync API. */
enum class SyncKind(val wire: String) {
    BOOKMARK_TYPE("bookmarkType"),
    LIBRARY("library"),
    CATEGORY("category"),
    CATEGORY_ENTRY("categoryEntry"),
    PROGRESS("progress"),
    BOOKMARK("bookmark"),
    NOTE("note"),
    COLLECTION("collection"),
    COLLECTION_ITEM("collectionItem"),
    IMAGE("image"),
    MATCH("match"),
    ;

    companion object {
        fun ofWire(name: String): SyncKind? = entries.firstOrNull { it.wire == name }
    }
}

/** An entry on the wire: the source id is a string, since it doesn't fit in a JavaScript number. */
@Serializable
data class SyncEntryRef(
    val source: String,
    val url: String,
    val title: String = "",
)

/**
 * One record as Duskreader PC's sync API sends and takes it (`drafts/f15/API.md`, "Records").
 *
 * @param key the PC's key for the record, left out in a push.
 * @param id the fields that say which record of the kind it is.
 * @param value null in a tombstone.
 * @param change the PC's change number, in a pull.
 * @param base in a push, the change number of the PC's version this one was made from.
 * @param details the stored Pornhwa Database details of a match.
 */
@Serializable
data class WireRecord(
    val kind: String,
    val key: String? = null,
    val entry: SyncEntryRef? = null,
    val id: JsonObject = JsonObject(emptyMap()),
    val value: JsonObject? = null,
    val deleted: Boolean = false,
    val updatedAt: Long = 0,
    val change: Long? = null,
    val base: Long? = null,
    val details: JsonElement? = null,
)

fun SyncRecord.toWire(): WireRecord {
    val isDeleted = deleted || isRemovedValue()
    return WireRecord(
        kind = data.kind.wire,
        entry = data.entry?.let { SyncEntryRef(it.sourceId.toString(), it.url, it.title) },
        id = data.wireId(),
        value = if (isDeleted) null else data.wireValue(),
        deleted = isDeleted,
        updatedAt = updatedAt,
        base = pcChange.takeIf { it > 0 },
        details = (data as? SyncData.Match)?.takeIf { !isDeleted && it.hasDetails }?.wireDetails(),
    )
}

/** Null for a record this app can't use, such as one of an unknown kind or with a missing field. */
fun WireRecord.toSyncRecord(): SyncRecord? {
    val kind = SyncKind.ofWire(kind) ?: return null
    val syncEntry = entry?.let { ref -> ref.source.toLongOrNull()?.let { SyncEntry(it, ref.url, ref.title) } }
    val data = runCatching { wireData(kind, syncEntry) }.getOrNull() ?: return null
    return SyncRecord(data, updatedAt, deleted, change ?: 0)
}

/** Kinds whose removal is a value, as the PC sends it, rather than a tombstone. */
private fun SyncRecord.isRemovedValue(): Boolean = when (val data = data) {
    is SyncData.Library -> !data.inLibrary
    is SyncData.Note -> data.text.isEmpty()
    else -> false
}

private fun SyncData.wireId(): JsonObject = when (this) {
    is SyncData.Library, is SyncData.Match -> JsonObject(emptyMap())
    is SyncData.Category -> jsonOf("name" to name)
    is SyncData.EntryCategory -> jsonOf("category" to category)
    is SyncData.Progress -> jsonOf("chapterUrl" to chapterUrl)
    is SyncData.BookmarkType -> jsonOf("name" to name)
    is SyncData.Bookmark -> jsonOf(
        "chapterNumber" to target.chapterNumber.normalizedChapter(),
        "sceneId" to target.sceneId,
        "type" to type,
    )
    is SyncData.Note -> jsonOf("chapterNumber" to chapterNumber.normalizedChapter())
    is SyncData.Collection -> jsonOf("name" to name)
    is SyncData.CollectionItem -> jsonOf(
        "collection" to collection,
        "chapterNumber" to target.chapterNumber.normalizedChapter(),
        "sceneId" to target.sceneId,
    )
    is SyncData.Image -> jsonOf("syncId" to syncId)
}

private fun SyncData.wireValue(): JsonObject = when (this) {
    is SyncData.Library -> jsonOf("addedAt" to (addedAt ?: 0L))
    // The PC counts from 1
    is SyncData.Category -> jsonOf("order" to order + 1)
    is SyncData.EntryCategory, is SyncData.BookmarkType, is SyncData.Bookmark, is SyncData.CollectionItem -> {
        JsonObject(emptyMap())
    }
    is SyncData.Progress -> jsonOf(
        "chapterNumber" to chapterNumber.normalizedChapter(),
        "read" to read,
        "lastPageRead" to lastPageRead,
        "lastReadAt" to (lastReadAt ?: 0L),
    )
    is SyncData.Note -> jsonOf("text" to text)
    is SyncData.Collection -> {
        val wireItems = items.map { target ->
            JsonObject(
                mapOf(
                    "entry" to JsonObject(
                        mapOf(
                            "source" to JsonPrimitive(target.entry.sourceId.toString()),
                            "url" to JsonPrimitive(target.entry.url),
                        ),
                    ),
                    "chapterNumber" to JsonPrimitive(target.chapterNumber.normalizedChapter()),
                    "sceneId" to JsonPrimitive(target.sceneId),
                ),
            )
        }
        JsonObject(mapOf("order" to JsonPrimitive(order + 1), "items" to JsonArray(wireItems)))
    }
    is SyncData.Image -> JsonObject(
        mapOf(
            "sha256" to JsonPrimitive(sha256),
            "fileType" to JsonPrimitive(fileType),
            "chapterNumber" to JsonPrimitive(chapterNumber),
            "page" to JsonPrimitive(page),
            "pageOffset" to JsonPrimitive(pageOffset),
            "crop" to jsonOf("left" to cropLeft, "top" to cropTop, "right" to cropRight, "bottom" to cropBottom),
            "flipped" to JsonPrimitive(isFlipped),
        ),
    )
    is SyncData.Match -> JsonObject(
        mapOf("seriesId" to (seriesId?.let(::JsonPrimitive) ?: JsonNull), "hasDetails" to JsonPrimitive(hasDetails)),
    )
}

private fun SyncData.Match.wireDetails(): JsonElement {
    return detailsJson.encodeToJsonElement(Details.serializer(), Details(seriesId!!, slug, title, characters, scenes))
}

private fun WireRecord.wireData(kind: SyncKind, syncEntry: SyncEntry?): SyncData? {
    val values = value ?: JsonObject(emptyMap())
    return when (kind) {
        SyncKind.LIBRARY -> SyncData.Library(
            entry = syncEntry ?: return null,
            inLibrary = !deleted,
            addedAt = values.long("addedAt")?.takeIf { it > 0 },
        )
        SyncKind.CATEGORY -> SyncData.Category(
            name = id.string("name") ?: return null,
            order = ((values.long("order") ?: 1) - 1).toInt().coerceAtLeast(0),
        )
        SyncKind.CATEGORY_ENTRY -> SyncData.EntryCategory(
            entry = syncEntry ?: return null,
            category = id.string("category") ?: return null,
        )
        SyncKind.PROGRESS -> SyncData.Progress(
            entry = syncEntry ?: return null,
            chapterUrl = id.string("chapterUrl") ?: return null,
            chapterNumber = values.double("chapterNumber") ?: -1.0,
            read = values.bool("read") == true,
            lastPageRead = values.long("lastPageRead")?.toInt() ?: 0,
            lastReadAt = values.long("lastReadAt")?.takeIf { it > 0 },
        )
        SyncKind.BOOKMARK_TYPE -> SyncData.BookmarkType(id.string("name") ?: return null)
        SyncKind.BOOKMARK -> SyncData.Bookmark(
            target = id.target(syncEntry ?: return null) ?: return null,
            type = id.string("type") ?: return null,
        )
        SyncKind.NOTE -> SyncData.Note(
            entry = syncEntry ?: return null,
            chapterNumber = id.double("chapterNumber")?.normalizedChapter() ?: return null,
            text = values.string("text").orEmpty(),
        )
        SyncKind.COLLECTION -> SyncData.Collection(
            name = id.string("name") ?: return null,
            order = ((values.long("order") ?: 1) - 1).toInt().coerceAtLeast(0),
            items = (values["items"] as? JsonArray).orEmpty().mapNotNull { item ->
                val fields = item as? JsonObject ?: return@mapNotNull null
                val ref = fields["entry"] as? JsonObject ?: return@mapNotNull null
                val sourceId = ref.string("source")?.toLongOrNull() ?: return@mapNotNull null
                fields.target(SyncEntry(sourceId, ref.string("url") ?: return@mapNotNull null, ""))
            },
        )
        SyncKind.COLLECTION_ITEM -> SyncData.CollectionItem(
            collection = id.string("collection") ?: return null,
            target = id.target(syncEntry ?: return null) ?: return null,
        )
        SyncKind.IMAGE -> {
            val crop = values["crop"] as? JsonObject ?: JsonObject(emptyMap())
            SyncData.Image(
                syncId = id.string("syncId") ?: return null,
                entry = syncEntry ?: return null,
                chapterNumber = values.double("chapterNumber") ?: NO_CHAPTER,
                page = values.long("page")?.toInt(),
                pageOffset = values.double("pageOffset"),
                cropLeft = crop.double("left") ?: 0.0,
                cropTop = crop.double("top") ?: 0.0,
                cropRight = crop.double("right") ?: 1.0,
                cropBottom = crop.double("bottom") ?: 1.0,
                isFlipped = values.bool("flipped") == true,
                sha256 = values.string("sha256")?.lowercase().orEmpty(),
                fileType = values.string("fileType").orEmpty(),
            )
        }
        SyncKind.MATCH -> {
            val seriesId = values.long("seriesId")
            val stored = details
                ?.let { runCatching { detailsJson.decodeFromJsonElement(Details.serializer(), it) }.getOrNull() }
                ?.takeIf { it.seriesId == seriesId }
            SyncData.Match(
                entry = syncEntry ?: return null,
                seriesId = seriesId,
                slug = stored?.slug.orEmpty(),
                title = stored?.title.orEmpty(),
                characters = stored?.characters.orEmpty(),
                scenes = stored?.scenes.orEmpty(),
            )
        }
    }
}

private fun JsonObject.target(syncEntry: SyncEntry): SyncTarget? {
    val chapterNumber = double("chapterNumber") ?: return null
    val sceneId = long("sceneId") ?: return null
    return SyncTarget(syncEntry, chapterNumber.normalizedChapter(), sceneId)
}

private fun jsonOf(vararg fields: Pair<String, Any>): JsonObject = JsonObject(
    fields.associate { (name, fieldValue) ->
        name to when (fieldValue) {
            is String -> JsonPrimitive(fieldValue)
            is Number -> JsonPrimitive(fieldValue)
            is Boolean -> JsonPrimitive(fieldValue)
            else -> error("Not a JSON value: $fieldValue")
        }
    },
)

internal fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.let {
    it.longOrNull ?: it.doubleOrNull?.toLong() ?: it.contentOrNull?.toLongOrNull()
}

internal fun JsonObject.double(name: String): Double? = (this[name] as? JsonPrimitive)?.doubleOrNull

internal fun JsonObject.bool(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull

/** What the PC stores of a match, which Android keeps in series_details. */
@Serializable
private data class Details(
    val seriesId: Long,
    val slug: String,
    val title: String,
    val characters: List<SeriesCharacter>,
    val scenes: List<SeriesScene>,
)

private val detailsJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

private const val NO_CHAPTER = -2.0

/** The record's value and time, as the conflict rules take them. */
fun WireRecord.state(): SyncState = SyncState(if (deleted) null else value, updatedAt, deleted)
