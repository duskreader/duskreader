package eu.kanade.presentation.manga.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal fun <T> LazyListScope.entryRows(
    values: List<T>,
    grid: Boolean,
    itemKey: (T) -> String,
    content: @Composable (T) -> Unit,
) {
    val columns = if (grid) 2 else 1
    items(
        count = (values.size + columns - 1) / columns,
        key = { itemKey(values[it * columns]) },
    ) { index ->
        if (!grid) {
            Box(Modifier.animateItem()) { content(values[index]) }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                repeat(columns) { column ->
                    val position = index * columns + column
                    if (position < values.size) {
                        val value = values[position]
                        key(itemKey(value)) {
                            Surface(
                                modifier = Modifier.weight(1f).padding(4.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.medium,
                            ) { content(value) }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
