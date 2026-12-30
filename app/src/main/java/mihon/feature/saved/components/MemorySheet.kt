package mihon.feature.saved.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.manga.components.SceneContent
import eu.kanade.presentation.manga.components.SceneSummary
import eu.kanade.presentation.util.formatChapterNumber
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.SavedItem
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

private const val SCREENSHOT_COLUMNS = 3
private val TYPING_PAUSE = 400.milliseconds

/** The scenes of a chapter or scene, with the screenshots and notes the user keeps for it. */
@Composable
fun MemorySheet(
    item: SavedItem,
    data: SavedData,
    onAddScreenshots: (chapterNumber: Double, List<Uri>) -> Unit,
    onDeleteScreenshot: (ChapterScreenshot) -> Unit,
    onNoteChange: (chapterNumber: Double, String) -> Unit,
    onOpenChapterClick: (() -> Unit)?,
    onDismissRequest: () -> Unit,
) {
    var chapterNumber by rememberSaveable { mutableDoubleStateOf(item.target.chapterNumber) }
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = item.title, style = MaterialTheme.typography.headlineSmall)
            if (item.scene != null) {
                SceneContent(scene = item.scene, characters = item.characters)
            }
            if (item.scenes.isNotEmpty()) {
                Text(
                    text = stringResource(MR.strings.series_scenes, item.scenes.size),
                    style = MaterialTheme.typography.titleMedium,
                )
                item.scenes.forEach { scene ->
                    SceneSummary(scene = scene, characters = item.characters.filter { it.id in scene.characterIds })
                }
            }
            Text(text = stringResource(MR.strings.saved_images), style = MaterialTheme.typography.titleMedium)
            if (item.chapterNumbers.size > 1) {
                ChapterChips(
                    chapterNumbers = item.chapterNumbers,
                    selected = chapterNumber,
                    onSelect = { chapterNumber = it },
                )
            }
            Screenshots(
                screenshots = item.getScreenshots(data),
                onAdd = { onAddScreenshots(chapterNumber, it) },
                onDelete = onDeleteScreenshot,
            )
            key(chapterNumber) {
                NoteField(
                    chapterNumber = chapterNumber,
                    note = data.notes[chapterNumber].orEmpty(),
                    onNoteChange = { onNoteChange(chapterNumber, it) },
                )
            }
            if (onOpenChapterClick != null) {
                Button(onClick = onOpenChapterClick, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(
                            MR.strings.series_open_chapter,
                            formatChapterNumber(item.target.chapterNumber),
                        ),
                    )
                }
            }
        }
    }
}

/** Picks which chapter of a scene gets the new screenshots and notes. */
@Composable
private fun ChapterChips(
    chapterNumbers: List<Double>,
    selected: Double,
    onSelect: (Double) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chapterNumbers.forEach {
            FilterChip(
                selected = it == selected,
                onClick = { onSelect(it) },
                label = { Text(text = stringResource(MR.strings.series_scene_chapter, formatChapterNumber(it))) },
            )
        }
    }
}

@Composable
private fun Screenshots(
    screenshots: List<ChapterScreenshot>,
    onAdd: (List<Uri>) -> Unit,
    onDelete: (ChapterScreenshot) -> Unit,
) {
    var openedId by remember { mutableStateOf<Long?>(null) }
    val currentOnAdd by rememberUpdatedState(onAdd)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) {
        if (it.isNotEmpty()) currentOnAdd(it)
    }

    screenshots.chunked(SCREENSHOT_COLUMNS).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { screenshot ->
                AsyncImage(
                    model = File(screenshot.path),
                    contentDescription = stringResource(
                        MR.strings.series_scene_chapter,
                        formatChapterNumber(screenshot.chapterNumber),
                    ),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(3f / 4f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { openedId = screenshot.id },
                )
            }
            repeat(SCREENSHOT_COLUMNS - row.size) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
    FilledTonalButton(
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Add,
            contentDescription = null,
            modifier = Modifier
                .padding(end = 8.dp)
                .size(18.dp),
        )
        Text(text = stringResource(MR.strings.saved_add_images))
    }

    val initialId = openedId
    if (initialId != null && screenshots.isNotEmpty()) {
        ScreenshotViewer(
            screenshots = screenshots,
            initialId = initialId,
            onDelete = {
                if (screenshots.size == 1) openedId = null
                onDelete(it)
            },
            onDismissRequest = { openedId = null },
        )
    }
}

@Composable
private fun NoteField(
    chapterNumber: Double,
    note: String,
    onNoteChange: (String) -> Unit,
) {
    val text = rememberTextFieldState(note)
    var savedText by remember { mutableStateOf(note) }
    val save = {
        val newText = text.text.toString()
        if (newText != savedText) {
            savedText = newText
            onNoteChange(newText)
        }
    }
    val currentSave by rememberUpdatedState(save)

    LaunchedEffect(text) {
        snapshotFlow { text.text.toString() }.collectLatest {
            delay(TYPING_PAUSE)
            currentSave()
        }
    }
    DisposableEffect(text) {
        onDispose { currentSave() }
    }

    OutlinedTextField(
        state = text,
        label = { Text(text = stringResource(MR.strings.saved_note, formatChapterNumber(chapterNumber))) },
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 10),
        modifier = Modifier.fillMaxWidth(),
    )
}
