package mihon.domain.pornhwadb.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getAndSet

@Inject
@SingleIn(AppScope::class)
class PornhwaDbPreferences(
    preferenceStore: PreferenceStore,
) {

    val apiKey: Preference<String> = preferenceStore.getString(Preference.privateKey("pornhwadb_api_key"), "")

    /** Whether the guide to adding an API key was already offered, which it is again after restoring a backup. */
    val shownApiKeyGuide: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("pornhwadb_shown_api_key_guide"),
        false,
    )

    val syncReading: Preference<Boolean> = preferenceStore.getBoolean("pornhwadb_sync_reading", false)

    /** Whether chapters the user read further elsewhere are marked as read without asking. */
    val importReading: Preference<Boolean> = preferenceStore.getBoolean("pornhwadb_import_reading", false)

    val lastImport: Preference<Long> = preferenceStore.getLong(Preference.appStateKey("pornhwadb_last_import"), 0)

    /** By series, up to where it was read both here and on Pornhwa Database. */
    val syncedChapters: Preference<Map<Long, Double>> = preferenceStore.getObjectFromString(
        key = Preference.appStateKey("pornhwadb_synced_chapters"),
        defaultValue = emptyMap(),
        serializer = { Json.encodeToString(it) },
        deserializer = { Json.decodeFromString(it) },
    )

    fun setSyncedChapter(seriesId: Long, chapterNumber: Double) {
        syncedChapters.getAndSet { synced ->
            synced + (seriesId to maxOf(chapterNumber, synced[seriesId] ?: chapterNumber))
        }
    }

    /** Whether series that aren't tracked yet are hidden from the user's public profile. */
    val syncPrivately: Preference<Boolean> = preferenceStore.getBoolean("pornhwadb_sync_privately", true)

    val blockGalleryAds: Preference<Boolean> = preferenceStore.getBoolean("pornhwadb_block_gallery_ads", true)

    /** Ids of the categories that aren't uploaded. Ids differ between devices, so backups leave them out. */
    val uploadCategoriesExclude: Preference<Set<String>> = preferenceStore.getStringSet(
        Preference.appStateKey("pornhwadb_upload_categories_exclude"),
    )
}
