package mihon.domain.library.model

data class LibraryTag(
    val name: String,
    val mangaCount: Int,
)

/** Sources write the same name with other capitals, spaces and hyphens. */
fun normalizeName(name: String): String {
    return name.lowercase().filter { !it.isWhitespace() && it != '-' && it != '_' }
}
