package eu.kanade.presentation.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.manga.components.CharacterPortrait
import mihon.domain.pornhwadb.model.SeriesDetails
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ReaderCharacters(
    details: SeriesDetails,
    chapterNumber: Double?,
    onDismiss: () -> Unit,
) {
    val (current, others) = remember(details, chapterNumber) {
        val ids = details.scenes
            .filter { chapterNumber != null && chapterNumber in it }
            .flatMapTo(mutableSetOf()) { it.characterIds }
        details.characters.partition { it.id in ids }
    }
    AdaptiveSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            for (group in listOf(current, others)) {
                if (group.isEmpty()) continue
                val title = when {
                    current.isEmpty() -> MR.strings.reader_characters
                    group === current -> MR.strings.reader_this_chapter
                    else -> MR.strings.reader_other_characters
                }
                item { Text(stringResource(title), style = MaterialTheme.typography.titleLarge) }
                items(group, key = { it.id }) { character ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CharacterPortrait(character, Modifier.width(72.dp))
                        Column {
                            Text(character.name, style = MaterialTheme.typography.titleMedium)
                            character.role?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
                            character.description?.let { Text(it) }
                        }
                    }
                }
            }
        }
    }
}
