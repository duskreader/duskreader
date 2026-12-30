package tachiyomi.data.release

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import tachiyomi.domain.release.model.Release

private const val UNIVERSAL = "universal"

@Serializable
data class GitLabRelease(
    @SerialName("tag_name")
    val version: String,
    val description: String? = null,
    val assets: Assets,
    @SerialName("_links")
    val links: Links,
) {
    /**
     * The release with the APK for the first of [supportedAbis] that has one, or the universal APK. Null when no file
     * fits.
     *
     * @param supportedAbis the ones of this device, the preferred one first.
     */
    fun toRelease(supportedAbis: List<String>): Release? {
        val apk = (supportedAbis + UNIVERSAL).firstNotNullOfOrNull { abi ->
            assets.links.find { it.name.endsWith("-$abi.apk") && it.url.startsWith("https://") }
        }
        return apk?.let {
            Release(
                version = version,
                info = description.orEmpty(),
                releaseLink = links.self,
                downloadLink = it.url,
            )
        }
    }

    @Serializable
    data class Assets(val links: List<AssetLink>)

    @Serializable
    data class AssetLink(val name: String, val url: String)

    @Serializable
    data class Links(val self: String)
}
