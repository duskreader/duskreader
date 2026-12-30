package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import mihon.domain.pornhwadb.model.toComparableTitle
import mihon.domain.pornhwadb.model.withoutBracketedNotes
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.PornhwaDbService
import tachiyomi.core.common.util.system.logcat

/** The titles of all series with a gallery, so search results can be checked without sending them anywhere. */
class GalleryTitles(private val titles: Set<String>) {

    val isEmpty: Boolean
        get() = titles.isEmpty()

    operator fun contains(title: String): Boolean {
        return !isEmpty && title.withoutBracketedNotes().toComparableTitle() in titles
    }

    companion object {
        val EMPTY = GalleryTitles(emptySet())
    }
}

@Inject
@SingleIn(AppScope::class)
class GetGalleryTitles(
    private val service: PornhwaDbService,
    private val preferences: PornhwaDbPreferences,
) {

    private val mutex = Mutex()
    private var loaded: GalleryTitles? = null

    /** Loaded once while the app runs. Empty without an API key or while they can't be loaded. */
    suspend fun await(): GalleryTitles = mutex.withLock {
        loaded?.let { return it }
        if (preferences.apiKey.get().isBlank()) return GalleryTitles.EMPTY

        try {
            val titles = service.getSeriesWithGallery()
                .mapNotNullTo(HashSet()) { it.title.toComparableTitle() }
            GalleryTitles(titles).also { loaded = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            GalleryTitles.EMPTY
        }
    }
}
