package mihon.domain.stats.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import mihon.domain.privacy.interactor.GetHiddenManga
import mihon.domain.stats.model.ReadChapter
import mihon.domain.stats.model.ReadManga
import mihon.domain.stats.model.ReadingHighlights
import mihon.domain.stats.model.ReadingPeriod
import tachiyomi.domain.history.repository.HistoryRepository
import kotlin.time.Instant

@Inject
class GetReadingHighlights(
    private val historyRepository: HistoryRepository,
    private val seriesDetailsRepository: SeriesDetailsRepository,
    private val getHiddenManga: GetHiddenManga,
) {

    suspend fun await(now: Instant, timeZone: TimeZone): Map<ReadingPeriod, ReadingHighlights> {
        val manga = historyRepository.getReadManga()
        val details = seriesDetailsRepository.getAllAsFlow().first()
        // The same chapter of several scanlators is read once
        val hiddenIds = getHiddenManga.await()
        val chapters = historyRepository.getReadChapters()
            .filterNot { it.mangaId in hiddenIds }
            .sortedByDescending { it.readAt }
            .distinctBy { it.mangaId to if (it.chapterNumber < 0) it.chapterId else it.chapterNumber }

        val today = now.toLocalDateTime(timeZone).date
        return ReadingPeriod.entries.associateWith { period ->
            val start = when (period) {
                ReadingPeriod.Month -> LocalDate(today.year, today.month, 1).atStartOfDayIn(timeZone)
                ReadingPeriod.Year -> LocalDate(today.year, 1, 1).atStartOfDayIn(timeZone)
                ReadingPeriod.AllTime -> null
            }
            val chaptersInPeriod = chapters.filter { start == null || (it.readAt != null && it.readAt >= start) }
            getHighlights(chaptersInPeriod, manga, details)
        }
    }

    private fun getHighlights(
        chapters: List<ReadChapter>,
        manga: List<ReadManga>,
        details: Map<Long, SeriesDetails>,
    ): ReadingHighlights {
        val chaptersByManga = chapters.groupBy { it.mangaId }
        return ReadingHighlights(
            chapterCount = chapters.size,
            tags = getTop(manga, chaptersByManga) { it.genre },
            artists = getTop(manga, chaptersByManga) { entry ->
                // Many sources only fill in one of the two
                entry.artist.splitNames().ifEmpty { entry.author.splitNames() }
            },
            characters = chaptersByManga
                .flatMap { (mangaId, read) -> getCharacters(mangaId, read, details[mangaId]) }
                .sortedByDescending { it.chapterCount }
                .take(LIMIT),
        )
    }

    private fun getTop(
        manga: List<ReadManga>,
        chapters: Map<Long, List<ReadChapter>>,
        getNames: (ReadManga) -> List<String>,
    ): List<ReadingHighlights.Named> {
        return manga
            .flatMap { entry ->
                val count = chapters[entry.id]?.size ?: return@flatMap emptyList()
                getNames(entry).filter { it.isNotBlank() }
                    .distinctBy(::normalize)
                    .map { ReadingHighlights.Named(it.trim(), count) }
            }
            .groupBy { normalize(it.name) }
            .map { (_, sameNames) ->
                ReadingHighlights.Named(
                    name = sameNames.groupingBy { it.name }.eachCount().maxBy { it.value }.key,
                    chapterCount = sameNames.sumOf { it.chapterCount },
                )
            }
            .sortedByDescending { it.chapterCount }
            .take(LIMIT)
    }

    private fun getCharacters(
        mangaId: Long,
        chapters: List<ReadChapter>,
        details: SeriesDetails?,
    ): List<ReadingHighlights.Character> {
        if (details == null) return emptyList()
        val counts = chapters
            .flatMap { chapter ->
                details.scenes.filter { chapter.chapterNumber in it }.flatMap { it.characterIds }.distinct()
            }
            .groupingBy { it }
            .eachCount()
        return details.characters.mapNotNull { character ->
            counts[character.id]?.let { ReadingHighlights.Character(mangaId, character, it) }
        }
    }

    private fun String?.splitNames(): List<String> = orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Sources write the same name with other capitals, spaces and hyphens. */
    private fun normalize(
        name: String,
    ): String = name.lowercase().filter { !it.isWhitespace() && it != '-' && it != '_' }

    private companion object {
        const val LIMIT = 10
    }
}
