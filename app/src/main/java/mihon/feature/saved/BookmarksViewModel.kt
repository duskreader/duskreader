package mihon.feature.saved

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import mihon.domain.pornhwadb.interactor.GetSeriesDetails
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.saved.interactor.GetSaved
import mihon.domain.saved.model.SavedChapter
import tachiyomi.domain.manga.model.MangaCover
import kotlin.time.Instant

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class BookmarksViewModel(
    getSaved: GetSaved,
    getSeriesDetails: GetSeriesDetails,
) : ViewModel() {

    private val chapters = getSaved.subscribeChapters()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val series = chapters
        .map { chapters -> chapters.mapTo(LinkedHashSet()) { it.mangaCover.mangaId } }
        .distinctUntilChanged()
        .flatMapLatest { getSeriesDetails.subscribe(it) }

    /** The entries with anything saved, or null while they load. */
    val entries: StateFlow<List<Entry>?> = combine(
        chapters,
        series,
        getSaved.subscribeEntryNotes(),
    ) { chapters, series, entryNotes ->
        val notes = entryNotes.associateBy { it.cover.mangaId }
        val chapterEntries = chapters.groupBy { it.mangaCover.mangaId }.map { (mangaId, mangaChapters) ->
            Entry(
                title = mangaChapters.first().mangaTitle,
                cover = mangaChapters.first().mangaCover,
                chapters = mangaChapters.map { it.toItemChapter() },
                series = series[mangaId],
                note = notes[mangaId]?.text,
                lastRead = mangaChapters.mapNotNull { it.readAt }.maxOrNull(),
            )
        }
        val listedIds = chapterEntries.mapTo(mutableSetOf()) { it.cover.mangaId }
        val noteEntries = entryNotes.filter { it.cover.mangaId !in listedIds }.map { note ->
            Entry(title = note.title, cover = note.cover, note = note.text)
        }
        (chapterEntries + noteEntries).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun SavedChapter.toItemChapter() = SavedItemChapter(chapterId, name, chapterNumber, read, bookmark)

    @Immutable
    data class Entry(
        val title: String,
        val cover: MangaCover,
        val chapters: List<SavedItemChapter> = emptyList(),
        val series: SeriesDetails? = null,
        val note: String? = null,
        val lastRead: Instant? = null,
    )
}
