package mihon.domain.pornhwadb.model

/** Sources add notes such as "(Uncensored)" or "[Official]" to titles. */
private val bracketedRegex = """\([^)]*\)|\[[^]]*]""".toRegex()

fun String.withoutBracketedNotes(): String = replace(bracketedRegex, " ").trim().ifEmpty { this }

/** The title without case and punctuation, which vary between sources, or null when nothing is left of it. */
fun String.toComparableTitle(): String? = lowercase().filter { it.isLetterOrDigit() }.ifEmpty { null }
