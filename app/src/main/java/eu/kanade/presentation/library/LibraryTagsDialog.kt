package eu.kanade.presentation.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import mihon.domain.library.model.LibraryTag
import mihon.domain.library.model.normalizeName
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun LibraryTagsDialog(
    tags: List<LibraryTag>?,
    selectedTags: List<String>,
    onTagClick: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val query = rememberTextFieldState()
    val queryText = query.text.trim().toString()
    val shownTags = remember(tags, queryText) {
        tags?.filter { it.name.contains(queryText, ignoreCase = true) }
    }
    val selectedNames = remember(selectedTags) { selectedTags.mapTo(HashSet(), ::normalizeName) }

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(MR.strings.library_tags),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            OutlinedTextField(
                state = query,
                lineLimits = TextFieldLineLimits.SingleLine,
                placeholder = { Text(text = stringResource(MR.strings.action_search_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            )
            when {
                shownTags == null -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                ) {
                    CircularProgressIndicator()
                }
                shownTags.isEmpty() -> Text(
                    text = stringResource(MR.strings.no_results_found),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
                else -> LazyColumn(modifier = Modifier.heightIn(max = 480.dp)) {
                    items(items = shownTags, key = { it.name }) { tag ->
                        TagRow(
                            tag = tag,
                            isSelected = normalizeName(tag.name) in selectedNames,
                            onClick = { onTagClick(tag.name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagRow(
    tag: LibraryTag,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onClick() })
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Checkbox(checked = isSelected, onCheckedChange = null)
        Text(
            text = tag.name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
        )
        Text(
            text = tag.mangaCount.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
