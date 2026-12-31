package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesScene
import kotlin.time.Instant

@Serializable
data class BackupSeriesDetails(
    @ProtoNumber(1) val seriesId: Long,
    @ProtoNumber(2) val slug: String = "",
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(4) val hasGallery: Boolean = false,
    @ProtoNumber(5) val characters: List<BackupSeriesCharacter> = emptyList(),
    @ProtoNumber(6) val scenes: List<BackupSeriesScene> = emptyList(),
    @ProtoNumber(7) val fetchedAt: Long = 0,
) {
    fun toSeriesDetails() = SeriesDetails(
        seriesId = seriesId,
        slug = slug,
        title = title,
        hasGallery = hasGallery,
        characters = characters.map { SeriesCharacter(it.id, it.name, it.image, it.role, it.description) },
        scenes = scenes.map {
            SeriesScene(it.id, it.chapterStart, it.chapterEnd, it.description, it.tags, it.characterIds)
        },
        fetchedAt = Instant.fromEpochMilliseconds(fetchedAt),
    )
}

@Serializable
data class BackupSeriesCharacter(
    @ProtoNumber(1) val id: Long,
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val image: String? = null,
    @ProtoNumber(4) val role: String? = null,
    @ProtoNumber(5) val description: String? = null,
)

@Serializable
data class BackupSeriesScene(
    @ProtoNumber(1) val id: Long,
    @ProtoNumber(2) val chapterStart: Double,
    @ProtoNumber(3) val chapterEnd: Double? = null,
    @ProtoNumber(4) val description: String? = null,
    @ProtoNumber(5) val tags: List<String> = emptyList(),
    @ProtoNumber(6) val characterIds: List<Long> = emptyList(),
)

fun SeriesDetails.toBackupSeriesDetails() = BackupSeriesDetails(
    seriesId = seriesId,
    slug = slug,
    title = title,
    hasGallery = hasGallery,
    characters = characters.map { BackupSeriesCharacter(it.id, it.name, it.image, it.role, it.description) },
    scenes = scenes.map {
        BackupSeriesScene(it.id, it.chapterStart, it.chapterEnd, it.description, it.tags, it.characterIds)
    },
    fetchedAt = fetchedAt.toEpochMilliseconds(),
)
