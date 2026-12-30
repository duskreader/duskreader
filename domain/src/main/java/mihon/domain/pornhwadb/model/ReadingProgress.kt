package mihon.domain.pornhwadb.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The user's reading status of a series on Pornhwa Database. */
data class ReadingProgress(
    val status: ReadingStatus,
    val currentChapter: Int?,
    val isPrivate: Boolean,
)

@Serializable
enum class ReadingStatus {
    @SerialName("reading")
    Reading,

    @SerialName("completed")
    Completed,

    @SerialName("dropped")
    Dropped,

    @SerialName("plan_to_read")
    PlanToRead,

    @SerialName("on_hold")
    OnHold,

    @SerialName("re_reading")
    ReReading,
}
