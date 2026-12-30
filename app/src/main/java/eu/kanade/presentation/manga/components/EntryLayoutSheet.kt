package eu.kanade.presentation.manga.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.PortraitStyle
import eu.kanade.presentation.components.AdaptiveSheet
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Composable
internal fun EntryLayoutSheet(onDismiss: () -> Unit) {
    val preferences = LocalContext.current.appGraph.uiPreferences
    val portrait by preferences.portraitStyle.collectAsState()
    AdaptiveSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text(stringResource(MR.strings.entry_layout), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(MR.strings.entry_portraits), modifier = Modifier.padding(top = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (style in PortraitStyle.entries) {
                    val label = when (style) {
                        PortraitStyle.Cropped -> MR.strings.label_default
                        PortraitStyle.Circle -> MR.strings.entry_circle
                        PortraitStyle.Square -> MR.strings.entry_square
                        PortraitStyle.Full -> MR.strings.entry_full
                    }
                    FilterChip(
                        selected = portrait == style,
                        onClick = { preferences.portraitStyle.set(style) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            val sections = listOf(
                MR.strings.reader_characters to preferences.characterGrid,
                MR.strings.chapters to preferences.chapterGrid,
                MR.strings.series_scenes_unknown to preferences.sceneGrid,
                MR.strings.saved_tab to preferences.savedGrid,
            )
            for ((label, preference) in sections) {
                val grid by preference.collectAsState()
                Text(stringResource(label))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !grid,
                        onClick = { preference.set(false) },
                        label = { Text(stringResource(MR.strings.entry_list)) },
                    )
                    FilterChip(
                        selected = grid,
                        onClick = { preference.set(true) },
                        label = { Text(stringResource(MR.strings.entry_grid)) },
                    )
                }
            }
        }
    }
}
