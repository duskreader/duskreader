package mihon.domain.pornhwadb.model

import androidx.compose.runtime.Immutable

/** @param creators the authors, then the artists who aren't also authors. */
@Immutable
data class SeriesSearchResult(
    val id: Long,
    val title: String,
    val coverUrl: String? = null,
    val creators: List<String> = emptyList(),
)
