package mihon.domain.phonesync.model

import io.kotest.matchers.shouldBe
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Runs Duskreader PC's shared rule cases (its tests/sync/rule-cases.json), so both apps decide conflicts alike. */
class SyncRulesTest {

    @TestFactory
    fun `shared rule cases`(): List<DynamicTest> {
        val text = javaClass.getResourceAsStream("/phonesync/rule-cases.json")!!.use { it.readBytes().decodeToString() }
        return json.decodeFromString<RuleCases>(text).cases.map { case ->
            DynamicTest.dynamicTest(case.name) {
                val zone = case.context?.zone?.let(ZoneId::of) ?: ZoneId.systemDefault()
                val context = SyncMergeContext(
                    concurrent = case.context?.concurrent == true,
                    pcLatestEntryAddedAt = case.context?.pcLatestEntryAddedAt,
                    phoneLatestEntryAddedAt = case.context?.phoneLatestEntryAddedAt,
                    otherVersionLabel = { pcLabel(it, zone) },
                )

                val result = SyncRules.merge(SyncKind.ofWire(case.kind)!!, case.pc?.state, case.phone.state, context)

                result shouldBe case.expect.state
            }
        }
    }

    /** The label as the PC writes it, in English; the app uses its translated string. */
    private fun pcLabel(version: OtherVersion, zone: ZoneId): String {
        val side = if (version.isPhone) "Phone" else "PC"
        val time = PC_TIME_FORMAT.format(Instant.ofEpochMilli(version.changedAt).atZone(zone))
        return "Other version ($side, $time):"
    }

    @Serializable
    private data class RuleCases(val cases: List<RuleCase>)

    @Serializable
    private data class RuleCase(
        val name: String,
        val kind: String,
        val pc: CaseState?,
        val phone: CaseState,
        val context: CaseContext? = null,
        val expect: CaseState,
    )

    @Serializable
    private data class CaseState(val value: JsonObject?, val updatedAt: Long, val deleted: Boolean) {
        val state: SyncState
            get() = SyncState(value, updatedAt, deleted)
    }

    @Serializable
    private data class CaseContext(
        val concurrent: Boolean = false,
        val pcLatestEntryAddedAt: Long? = null,
        val phoneLatestEntryAddedAt: Long? = null,
        val zone: String? = null,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val PC_TIME_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH)
    }
}
