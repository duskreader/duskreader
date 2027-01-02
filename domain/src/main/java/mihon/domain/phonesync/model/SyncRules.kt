package mihon.domain.phonesync.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The state one side has of a record, as the conflict rules take it. */
data class SyncState(
    val value: JsonObject?,
    val updatedAt: Long,
    val deleted: Boolean,
)

/** The side and time of the version of a note that is kept below the newer one. */
data class OtherVersion(
    val isPhone: Boolean,
    val changedAt: Long,
)

/**
 * What a rule needs to know besides the two states.
 *
 * @param concurrent for notes: both sides changed the note since the version the other one was made from.
 * @param pcLatestEntryAddedAt for categories: when an entry was last added to the category on the PC.
 * @param phoneLatestEntryAddedAt for categories: when an entry was last added to the category on the phone.
 * @param otherVersionLabel the line above the older text of a note both sides changed.
 */
data class SyncMergeContext(
    val concurrent: Boolean = false,
    val pcLatestEntryAddedAt: Long? = null,
    val phoneLatestEntryAddedAt: Long? = null,
    val otherVersionLabel: (OtherVersion) -> String = { "" },
)

/**
 * The conflict rules both apps share (Duskreader PC's docs/SYNC.md and its SyncRules.kt): [merge] is what both end up
 * with. Ties go to the PC, so both sides decide the same way. The PC's tests/sync/rule-cases.json lists the cases.
 */
object SyncRules {

    fun merge(kind: SyncKind, pc: SyncState?, phone: SyncState, context: SyncMergeContext): SyncState {
        if (pc == null) return phone
        return when (kind) {
            SyncKind.LIBRARY -> library(pc, phone)
            SyncKind.CATEGORY -> category(pc, phone, context)
            SyncKind.PROGRESS -> progress(pc, phone)
            SyncKind.NOTE -> note(pc, phone, context)
            SyncKind.IMAGE -> image(pc, phone)
            SyncKind.BOOKMARK_TYPE, SyncKind.CATEGORY_ENTRY, SyncKind.BOOKMARK, SyncKind.COLLECTION_ITEM -> {
                presence(pc, phone)
            }
            SyncKind.COLLECTION, SyncKind.MATCH -> newest(pc, phone)
        }
    }

    private fun newest(pc: SyncState, phone: SyncState) = if (phone.updatedAt > pc.updatedAt) phone else pc

    /** In the library or not: newest wins. The date added is the earliest of the two. */
    private fun library(pc: SyncState, phone: SyncState): SyncState {
        val winner = newest(pc, phone)
        if (winner.deleted || pc.deleted || phone.deleted) return winner
        val addedAt = listOfNotNull(pc.value?.long("addedAt"), phone.value?.long("addedAt"))
            .filter { it > 0 }
            .minOrNull()
        return winner.copy(value = JsonObject(mapOf("addedAt" to JsonPrimitive(addedAt ?: 0))))
    }

    /** Something that is there or not: a removal wins only over an older add. */
    private fun presence(pc: SyncState, phone: SyncState): SyncState = when {
        pc.deleted == phone.deleted -> pc
        phone.deleted -> if (phone.updatedAt > pc.updatedAt) phone else pc
        else -> if (pc.updatedAt > phone.updatedAt) pc else phone
    }

    /** The order: newest wins. A deleted category comes back if the other side added an entry to it afterwards. */
    private fun category(pc: SyncState, phone: SyncState, context: SyncMergeContext): SyncState = when {
        !pc.deleted && !phone.deleted -> newest(pc, phone)
        pc.deleted && phone.deleted -> pc
        phone.deleted -> {
            val addedLater = (context.pcLatestEntryAddedAt ?: 0) > phone.updatedAt
            if (phone.updatedAt > pc.updatedAt && !addedLater) phone else pc
        }
        else -> {
            val addedLater = (context.phoneLatestEntryAddedAt ?: 0) > pc.updatedAt
            if (pc.updatedAt > phone.updatedAt && !addedLater) pc else phone
        }
    }

    /** Read wins; the last page is the highest, and cleared once the chapter is read; the last read time the latest. */
    private fun progress(pc: SyncState, phone: SyncState): SyncState {
        val pcValue = pc.value?.takeUnless { pc.deleted } ?: return phone
        val phoneValue = phone.value?.takeUnless { phone.deleted } ?: return pc
        val read = pcValue.bool("read") == true || phoneValue.bool("read") == true
        val highestPage = maxOf(pcValue.long("lastPageRead") ?: 0, phoneValue.long("lastPageRead") ?: 0)
        val lastReadAt = maxOf(pcValue.long("lastReadAt") ?: 0, phoneValue.long("lastReadAt") ?: 0)
        val chapterNumber = pcValue["chapterNumber"] ?: phoneValue["chapterNumber"] ?: JsonPrimitive(-1.0)
        val value = JsonObject(
            mapOf(
                "chapterNumber" to chapterNumber,
                "read" to JsonPrimitive(read),
                "lastPageRead" to JsonPrimitive(if (read) 0 else highestPage),
                "lastReadAt" to JsonPrimitive(lastReadAt),
            ),
        )
        return SyncState(value, maxOf(pc.updatedAt, phone.updatedAt), false)
    }

    /** Crop, flip and chapter: newest wins. A deletion wins over edits made before it or at the same time. */
    private fun image(pc: SyncState, phone: SyncState): SyncState = when {
        pc.deleted && phone.deleted -> pc
        pc.deleted -> if (phone.updatedAt > pc.updatedAt) phone else pc
        phone.deleted -> if (phone.updatedAt >= pc.updatedAt) phone else pc
        else -> newest(pc, phone)
    }

    /**
     * Newest edit wins. If both sides changed the note and the texts differ, the older text is kept below the newer
     * under the other version's label. An empty note is a deletion. A text that already holds the other one, from a
     * merge made before, isn't merged again.
     */
    private fun note(pc: SyncState, phone: SyncState, context: SyncMergeContext): SyncState {
        val pcText = pc.noteText()
        val phoneText = phone.noteText()
        if (pcText == phoneText) return pc
        if (!context.concurrent || pcText.isEmpty() || phoneText.isEmpty()) return newest(pc, phone)
        if (phoneText in pcText) return pc
        if (pcText in phoneText) return phone

        val phoneIsNewer = phone.updatedAt > pc.updatedAt
        val newerText = if (phoneIsNewer) phoneText else pcText
        val olderText = if (phoneIsNewer) pcText else phoneText
        val other = OtherVersion(
            isPhone = !phoneIsNewer,
            changedAt = if (phoneIsNewer) pc.updatedAt else phone.updatedAt,
        )
        val text = "$newerText\n\n${context.otherVersionLabel(other)}\n$olderText"
        val value = JsonObject(mapOf("text" to JsonPrimitive(text)))
        // Newer than both, so the merged text wins over either of them later on
        return SyncState(value, maxOf(pc.updatedAt, phone.updatedAt) + 1, false)
    }

    private fun SyncState.noteText(): String = if (deleted) "" else value?.string("text").orEmpty().trim()
}

/**
 * What a round keeps of a record that changed on the PC.
 *
 * @param storeOnPhone whether [record] differs from what the phone has.
 * @param sendToPc whether [record] differs from what the PC has, so it is sent back.
 */
data class Merged(
    val record: SyncRecord,
    val storeOnPhone: Boolean,
    val sendToPc: Boolean,
)

/**
 * Merges a record the PC sent with the phone's own change to it by [SyncRules], both with times by the PC's clock.
 *
 * @param phone the phone's version, only when it changed since the PC last had it. Without one the PC's is taken.
 */
fun mergeRecords(phone: SyncRecord?, pc: SyncRecord, context: SyncMergeContext): Merged {
    if (phone == null) return Merged(pc, storeOnPhone = true, sendToPc = false)
    require(phone.data.key == pc.data.key) { "Different records: ${phone.data.key}, ${pc.data.key}" }

    val pcWire = pc.toWire()
    val result = SyncRules.merge(pc.data.kind, pcWire.state(), phone.toWire().state(), context)
    val merged = pcWire.copy(value = result.value, deleted = result.deleted, updatedAt = result.updatedAt)
        .toSyncRecord()
        ?.copy(pcChange = pc.pcChange)
        ?: pc
    return Merged(merged, storeOnPhone = !merged.isSameAs(phone), sendToPc = !merged.isSameAs(pc))
}
