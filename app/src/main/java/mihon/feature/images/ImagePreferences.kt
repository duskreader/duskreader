package mihon.feature.images

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum

/** What is written on the images in a grid. */
enum class ImageText(val hasTitle: Boolean, val hasChapter: Boolean) {
    None(hasTitle = false, hasChapter = false),
    Title(hasTitle = true, hasChapter = false),
    Chapter(hasTitle = false, hasChapter = true),
    TitleAndChapter(hasTitle = true, hasChapter = true),
}

enum class SeriesSort { LatestImage, MostImages, Title }

@Inject
@SingleIn(AppScope::class)
class ImagePreferences(
    private val preferenceStore: PreferenceStore,
) {

    val showAlbums = preferenceStore.getBoolean("images_show_albums", false)
    val text = preferenceStore.getEnum("images_text", ImageText.TitleAndChapter)
    val seriesSort = preferenceStore.getEnum("images_series_sort", SeriesSort.LatestImage)

    /** Entry ids, which are different after restoring a backup. */
    val pinnedSeries = preferenceStore.getStringSet(Preference.appStateKey("images_pinned_series"))

    /** The index in [ZoomSizes]. */
    fun size(isLandscape: Boolean) = preferenceStore.getInt("images_size${suffix(isLandscape)}", ZoomSizes.DEFAULT)

    fun albumSize(isLandscape: Boolean) = preferenceStore.getInt(
        "images_album_size${suffix(isLandscape)}",
        ZoomSizes.DEFAULT,
    )

    private fun suffix(isLandscape: Boolean) = if (isLandscape) "_landscape" else ""
}
