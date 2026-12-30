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
    val entries: StateFlow<List<Entry>?> = combine(chapters, series) { chapters, series ->
        chapters.groupBy { it.mangaCover.mangaId }.map { (mangaId, mangaChapters) ->
            Entry(
                title = mangaChapters.first().mangaTitle,
                cover = mangaChapters.first().mangaCover,
                chapters = mangaChapters.map { it.toItemChapter() },
                series = series[mangaId],
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val notes = combine(entries, getSaved.subscribeEntryNotes(), getSaved.subscribe()) { loaded, entryNotes, saved ->
        if (loaded == null) return@combine null
        buildList<Note> {
            for (note in entryNotes) {
                add(Note(note.mangaId, note.title, note.text))
            }
            for (entry in loaded) {
                val mangaId = entry.cover.mangaId
                val chapterNotes = saved[mangaId]?.notes ?: continue
                for (chapter in entry.chapters.distinctBy { it.number }) {
                    val text = chapterNotes[chapter.number] ?: continue
                    add(Note(mangaId, entry.title, text, chapter))
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    data class Note(
        val mangaId: Long,
        val title: String,
        val text: String,
        val chapter: SavedItemChapter? = null,
    ) {
        fun matchingText(query: String): String? {
            if (query.isEmpty()) return text
            val index = text.indexOf(query, ignoreCase = true)
            if (index < 0) return null
            val start = text.lastIndexOf('\n', startIndex = index - 1) + 1
            val end = text.indexOf('\n', startIndex = index + query.length)
            return text.substring(start, if (end < 0) text.length else end)
        }
    }

    private fun SavedChapter.toItemChapter() = SavedItemChapter(chapterId, name, chapterNumber, read, bookmark)

    @Immutable
    data class Entry(
        val title: String,
        val cover: MangaCover,
        val chapters: List<SavedItemChapter>,
        val series: SeriesDetails?,
    )
}
