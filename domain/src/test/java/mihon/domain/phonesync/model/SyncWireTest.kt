package mihon.domain.phonesync.model

import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mihon.domain.pornhwadb.model.SeriesCharacter
import org.junit.jupiter.api.Test

class SyncWireTest {

    private val entry = SyncEntry(sourceId = 9_007_199_254_740_993, url = "/series/made-up", title = "Made-up Series")

    @Test
    fun `a note goes as the PC's API describes it`() {
        val record = SyncRecord(SyncData.Note(entry, 3.0, "A made-up note"), updatedAt = 1000, pcChange = 17)

        json.encodeToString(record.toWire()) shouldBe """{"kind":"note","entry":{"source":"9007199254740993",""" +
            """"url":"/series/made-up","title":"Made-up Series"},"id":{"chapterNumber":3.0},""" +
            """"value":{"text":"A made-up note"},"deleted":false,"updatedAt":1000,"base":17}"""
    }

    @Test
    fun `an empty note goes as a deletion`() {
        val wire = SyncRecord(SyncData.Note(entry, 3.0, ""), updatedAt = 1000).toWire()

        wire.deleted shouldBe true
        wire.value shouldBe null
    }

    @Test
    fun `orders count from 1 on the wire`() {
        val wire = SyncRecord(SyncData.Category("Made-up", order = 0), updatedAt = 1).toWire()

        wire.value shouldBe JsonObject(mapOf("order" to JsonPrimitive(1)))
        wire.toSyncRecord()?.data shouldBe SyncData.Category("Made-up", order = 0)
    }

    @Test
    fun `every kind comes back as it went`() {
        val target = SyncTarget(entry, 12.5, 4)
        val records = listOf(
            SyncRecord(SyncData.Library(entry, inLibrary = true, addedAt = 900), 1),
            SyncRecord(SyncData.Library(entry, inLibrary = false, addedAt = null), 1, deleted = true),
            SyncRecord(SyncData.EntryCategory(entry, "Made-up"), 1),
            SyncRecord(
                SyncData.Progress(entry, "/chapter/1", 1.0, read = false, lastPageRead = 5, lastReadAt = 800),
                1,
            ),
            SyncRecord(SyncData.BookmarkType(""), 1),
            SyncRecord(SyncData.Bookmark(target, "Made-up type"), 1),
            SyncRecord(SyncData.Collection("Made-up", 2, listOf(target.copy(entry = entry.copy(title = "")))), 1),
            SyncRecord(SyncData.CollectionItem("Made-up", target), 1, deleted = true),
            SyncRecord(
                SyncData.Image("made-up-id", entry, 2.0, null, null, 0.1, 0.2, 0.9, 1.0, true, "ab".repeat(32), "png"),
                1,
            ),
            SyncRecord(
                SyncData.Match(
                    entry,
                    seriesId = 42,
                    slug = "made-up",
                    title = "Made-up",
                    characters = listOf(SeriesCharacter(1, "Made-up character", null, null, null)),
                ),
                1,
            ),
            SyncRecord(SyncData.Match(entry, seriesId = null), 1),
        )

        records.forEach { record ->
            val wire = json.decodeFromString<WireRecord>(json.encodeToString(record.toWire()))

            wire.toSyncRecord() shouldBe record
        }
    }

    @Test
    fun `an unknown kind is left out`() {
        WireRecord(kind = "made-up").toSyncRecord() shouldBe null
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}
