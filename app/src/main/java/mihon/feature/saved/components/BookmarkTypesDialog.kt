package mihon.feature.saved.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.model.BookmarkType
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Delete
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun BookmarkType.getDisplayName(): String {
    return if (isFavorite) stringResource(MR.strings.saved_favorite) else name
}

@Composable
fun BookmarkTypesDialog(
    types: List<BookmarkType>,
    selectedIds: Set<Long>,
    onToggle: (typeId: Long) -> Unit,
    onCreate: (name: String) -> Unit,
    onDelete: (typeId: Long) -> Unit,
    collections: List<BookmarkCollection>,
    selectedCollectionIds: Set<Long>,
    onToggleCollection: (collectionId: Long) -> Unit,
    onCreateCollection: (name: String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var typeToDelete by remember { mutableStateOf<BookmarkType?>(null) }
    typeToDelete?.let { type ->
        AlertDialog(
            onDismissRequest = { typeToDelete = null },
            title = { Text(text = stringResource(MR.strings.saved_delete_type)) },
            text = { Text(text = stringResource(MR.strings.saved_delete_type_message, type.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(type.id)
                        typeToDelete = null
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { typeToDelete = null }) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = stringResource(MR.strings.saved_bookmark_types)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                types.forEach { type ->
                    ToggleRow(
                        name = type.getDisplayName(),
                        selected = type.id in selectedIds,
                        onToggle = { onToggle(type.id) },
                        onDeleteClick = { typeToDelete = type }.takeIf { !type.isFavorite },
                    )
                }
                NewNameField(
                    label = stringResource(MR.strings.saved_new_type),
                    existsMessage = stringResource(MR.strings.saved_type_exists),
                    names = types.map { it.name },
                    onCreate = onCreate,
                )
                Text(
                    text = stringResource(MR.strings.collections),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                )
                collections.forEach { collection ->
                    ToggleRow(
                        name = collection.name,
                        selected = collection.id in selectedCollectionIds,
                        onToggle = { onToggleCollection(collection.id) },
                    )
                }
                NewNameField(
                    label = stringResource(MR.strings.collection_new),
                    existsMessage = stringResource(MR.strings.collection_exists),
                    names = collections.map { it.name },
                    onCreate = onCreateCollection,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(text = stringResource(MR.strings.action_close)) }
        },
    )
}

@Composable
private fun ToggleRow(
    name: String,
    selected: Boolean,
    onToggle: () -> Unit,
    onDeleteClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = null)
        Text(
            text = name,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
        )
        if (onDeleteClick != null) {
            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Delete,
                    contentDescription = stringResource(MR.strings.action_delete),
                )
            }
        }
    }
}

@Composable
private fun NewNameField(
    label: String,
    existsMessage: String,
    names: List<String>,
    onCreate: (name: String) -> Unit,
) {
    val name = rememberTextFieldState()
    val trimmedName = name.text.trim().toString()
    val exists = names.any { it.equals(trimmedName, ignoreCase = true) && trimmedName.isNotEmpty() }
    val onAdd = {
        if (trimmedName.isNotEmpty() && !exists) {
            onCreate(trimmedName)
            name.clearText()
        }
    }
    OutlinedTextField(
        state = name,
        label = { Text(text = label) },
        isError = exists,
        supportingText = if (exists) ({ Text(text = existsMessage) }) else null,
        lineLimits = TextFieldLineLimits.SingleLine,
        onKeyboardAction = { onAdd() },
        trailingIcon = {
            IconButton(onClick = onAdd, enabled = trimmedName.isNotEmpty() && !exists) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Add,
                    contentDescription = stringResource(MR.strings.action_add),
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    )
}
