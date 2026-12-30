package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.toComparableTitle
import mihon.domain.pornhwadb.model.withApostropheVariants
import mihon.domain.pornhwadb.model.withoutBracketedNotes
import mihon.domain.pornhwadb.service.PornhwaDbService

@Inject
class SearchSeries(
    private val service: PornhwaDbService,
) {

    /**
     * The search only finds exact phrases, so parts of the title are tried while nothing is found. A part can find many
     * series, so those that share the most words with the title come first.
     */
    suspend fun await(title: String): List<SeriesSearchResult> {
        val phrase = title.withoutBracketedNotes()
        val words = phrase.split(whitespaceRegex)
        val startOfTitle = words.take(WORDS_IN_PART).joinToString(" ")
        val endOfTitle = words.takeLast(WORDS_IN_PART).joinToString(" ")
        val longestWord = words.maxBy { it.length }

        val comparableWords = phrase.toComparableWords()
        return listOf(phrase, startOfTitle, endOfTitle, longestWord)
            .flatMap { it.withApostropheVariants() }
            .distinct()
            .firstNotNullOfOrNull { query -> service.search(query).ifEmpty { null } }
            .orEmpty()
            .sortedByDescending { series -> series.title.toComparableWords().count { it in comparableWords } }
    }

    private fun String.toComparableWords(): Set<String> {
        return split(whitespaceRegex).mapNotNullTo(mutableSetOf()) { it.toComparableTitle() }
    }

    companion object {
        private const val WORDS_IN_PART = 2
        private val whitespaceRegex = Regex("\\s+")
    }
}
