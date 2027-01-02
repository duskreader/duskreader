package mihon.data.phonesync

import kotlinx.serialization.Serializable
import mihon.domain.phonesync.model.WireRecord

// The bodies of the sync API of Duskreader PC, under /api/v1/duskreader/sync (drafts/f15/API.md)

@Serializable
internal data class PairRequest(val code: String, val name: String, val allowUnencrypted: Boolean)

@Serializable
internal data class PairResponse(val deviceId: Int, val token: String, val serverTime: Long)

@Serializable
internal data class PullRequest(val cursor: Long, val clientTime: Long, val limit: Int)

@Serializable
internal data class PullResponse(
    val records: List<WireRecord>,
    val cursor: Long,
    val more: Boolean,
    val full: Boolean,
    val serverTime: Long,
)

@Serializable
internal data class PushRequest(val cursor: Long, val clientTime: Long, val changes: List<WireRecord>)

@Serializable
internal data class PushRefused(val index: Int, val reason: String)

@Serializable
internal data class PushResponse(
    val cursor: Long,
    val serverTime: Long,
    val merged: List<WireRecord>,
    val refused: List<PushRefused>,
    val needFiles: List<String>,
)

@Serializable
internal data class MissingImagesRequest(val hashes: List<String>)

@Serializable
internal data class MissingImagesResponse(val missing: List<String>)
