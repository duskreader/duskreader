package mihon.feature.privacy

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import mihon.core.metro.AppCoroutineScope
import mihon.domain.privacy.interactor.GetHiddenManga

/** What is private, kept ready for places that can't wait for the database. */
@Inject
@SingleIn(AppScope::class)
class PrivateEntries(
    @AppCoroutineScope scope: CoroutineScope,
    getHiddenManga: GetHiddenManga,
) {
    private val privateIds = getHiddenManga.subscribePrivate()
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** The entries that can't be opened now, or null while that isn't known yet. */
    val hiddenIds: StateFlow<Set<Long>?> = getHiddenManga.subscribe()
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Whether the entry must not be named outside of the app. */
    fun isPrivate(mangaId: Long): Boolean = privateIds.value?.contains(mangaId) != false
}
