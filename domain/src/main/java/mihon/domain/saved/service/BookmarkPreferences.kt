package mihon.domain.saved.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import mihon.domain.saved.model.BookmarkType
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@SingleIn(AppScope::class)
class BookmarkPreferences(
    preferenceStore: PreferenceStore,
) {

    val lastTypeId: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("last_bookmark_type"),
        BookmarkType.FAVORITE_ID,
    )
}
