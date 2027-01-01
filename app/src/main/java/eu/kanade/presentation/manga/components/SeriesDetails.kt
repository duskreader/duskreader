package eu.kanade.presentation.manga.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.domain.ui.PortraitStyle
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.ui.manga.MangaViewModel
import mihon.app.di.appGraph
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.feature.saved.SavedItem
import mihon.feature.saved.SavedUi
import mihon.feature.saved.components.SavedButtons
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.OpenInNew
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.KeyboardArrowUp
import mihon.icons.materialsymbols.rounded.Photo
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.Star
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.secondaryItemAlpha

private const val MAX_FACES = 3
private const val GRID_SUMMARY_LINES = 4
private val MIN_CHARACTER_WIDTH = 84.dp
private val CHARACTER_SPACING = 8.dp
private val CHARACTERS_PADDING = 16.dp

@Composable
fun SeriesGalleryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Photo,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(MR.strings.series_open_gallery),
            modifier = Modifier.padding(horizontal = 8.dp),
            maxLines = 1,
        )
        Icon(
            imageVector = MaterialSymbols.AutoMirroredRounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** Shown instead of the gallery button while the entry isn't matched with a series. */
@Composable
fun FindSeriesButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(MR.strings.series_find),
            modifier = Modifier.padding(start = 8.dp),
            maxLines = 1,
        )
    }
}

/**
 * @param width of the list, which decides how many characters fit in a row.
 * @param swipeRow whether the characters are in a row to swipe through while not [expanded], instead of hidden.
 */
fun LazyListScope.seriesCharacters(
    details: SeriesDetails,
    width: Dp,
    grid: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCharacterClick: (SeriesCharacter) -> Unit,
    onRateClick: () -> Unit,
    onCreditClick: () -> Unit,
    onChangeMatchClick: () -> Unit,
    selectedCharacterId: Long? = null,
    swipeRow: Boolean = false,
) {
    val characters = details.characters
    // The colours are for the lines of the scenes in the chapter list
    val hasScenes = details.scenes.isNotEmpty()
    if (characters.isNotEmpty()) {
        item(key = "characters-header", contentType = "characters-header") {
            CharactersHeader(
                count = characters.size,
                expanded = expanded,
                onExpandedChange = onExpandedChange,
                showSeeAll = swipeRow,
            )
        }
    }
    if (!expanded && swipeRow && characters.isNotEmpty()) {
        item(key = "characters-swipe-row", contentType = "characters-swipe-row") {
            CharacterSwipeRow(
                characters = characters,
                showColors = hasScenes,
                selectedId = selectedCharacterId,
                onCharacterClick = onCharacterClick,
                modifier = Modifier.animateItem(),
            )
        }
    }
    if (expanded && !grid) {
        items(count = characters.size, key = { "person-${characters[it].id}" }) { index ->
            val character = characters[index]
            val color = rememberCharacterColors(characters)[character.id].takeIf { hasScenes }
            val textColor = characterTextColor(character.id == selectedCharacterId)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .characterSelection(character.id == selectedCharacterId) { onCharacterClick(character) }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CharacterPortrait(character, Modifier.width(72.dp))
                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        color?.let { CharacterColorDot(it) }
                        Text(character.name, color = textColor, style = MaterialTheme.typography.titleMedium)
                    }
                    character.role?.let { Text(it, color = textColor, style = MaterialTheme.typography.labelLarge) }
                    character.description?.let { Text(it, color = textColor) }
                }
            }
        }
    } else if (expanded) {
        val rowWidth = width - CHARACTERS_PADDING * 2 + CHARACTER_SPACING
        val columns = (rowWidth / (MIN_CHARACTER_WIDTH + CHARACTER_SPACING)).toInt().coerceAtLeast(1)
        items(
            count = (characters.size + columns - 1) / columns,
            key = { "characters-$it" },
            contentType = { "characters" },
        ) { rowIndex ->
            CharacterRow(
                characters = characters,
                firstIndex = rowIndex * columns,
                columns = columns,
                showColors = hasScenes,
                selectedId = selectedCharacterId,
                onCharacterClick = onCharacterClick,
                modifier = Modifier.animateItem(),
            )
        }
    }
    item(key = "characters-credit", contentType = "characters-credit") {
        FlowRow(
            modifier = Modifier
                .animateItem()
                // One line leaves more room for the chapters on a phone
                .then(if (swipeRow) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 4.dp),
        ) {
            TextButton(onClick = onRateClick) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Star,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(text = stringResource(MR.strings.series_rate), modifier = Modifier.padding(start = 8.dp))
            }
            TextButton(onClick = onCreditClick) {
                Text(text = stringResource(MR.strings.series_credit))
            }
            TextButton(onClick = onChangeMatchClick) {
                Text(text = stringResource(MR.strings.series_change))
            }
        }
    }
}

@Composable
private fun CharactersHeader(
    count: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    showSeeAll: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = expanded, role = Role.Button, onValueChange = onExpandedChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(MR.strings.series_characters, count),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (showSeeAll && !expanded) {
            Text(
                text = stringResource(MR.strings.series_characters_see_all),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Icon(
            imageVector = if (expanded) {
                MaterialSymbols.Rounded.KeyboardArrowUp
            } else {
                MaterialSymbols.Rounded.KeyboardArrowDown
            },
            contentDescription = null,
        )
    }
}

@Composable
private fun CharacterSwipeRow(
    characters: List<SeriesCharacter>,
    showColors: Boolean,
    selectedId: Long?,
    onCharacterClick: (SeriesCharacter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = rememberCharacterColors(characters)
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = CHARACTERS_PADDING, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(CHARACTER_SPACING),
    ) {
        itemsIndexed(items = characters, key = { _, character -> character.id }) { index, character ->
            CharacterCell(
                characters = characters,
                index = index,
                color = colors[character.id].takeIf { showColors },
                isSelected = character.id == selectedId,
                onClick = { onCharacterClick(character) },
                modifier = Modifier.width(MIN_CHARACTER_WIDTH),
                maxNameLines = 1,
            )
        }
    }
}

@Composable
private fun CharacterRow(
    characters: List<SeriesCharacter>,
    firstIndex: Int,
    columns: Int,
    showColors: Boolean,
    selectedId: Long?,
    onCharacterClick: (SeriesCharacter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = rememberCharacterColors(characters)
    Row(
        modifier = modifier.padding(horizontal = CHARACTERS_PADDING, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(CHARACTER_SPACING),
    ) {
        repeat(columns) { column ->
            val index = firstIndex + column
            if (index < characters.size) {
                CharacterCell(
                    characters = characters,
                    index = index,
                    color = colors[characters[index].id].takeIf { showColors },
                    isSelected = characters[index].id == selectedId,
                    onClick = { onCharacterClick(characters[index]) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Modifier.characterSelection(isSelected: Boolean, onClick: () -> Unit): Modifier {
    val color = MaterialTheme.colorScheme.secondaryContainer
    return this
        .background(if (isSelected) color else Color.Transparent)
        .selectable(selected = isSelected, onClick = onClick)
}

@Composable
private fun characterTextColor(isSelected: Boolean): Color {
    return if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else LocalContentColor.current
}

@Composable
private fun CharacterCell(
    characters: List<SeriesCharacter>,
    index: Int,
    color: Color?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxNameLines: Int = Int.MAX_VALUE,
) {
    val character = characters[index]
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .characterSelection(isSelected, onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CharacterPeek(characters = characters, index = index) {
            CharacterPortrait(character, Modifier.fillMaxWidth())
        }
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            color?.let { CharacterColorDot(it) }
            Text(
                text = character.name,
                color = characterTextColor(isSelected),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                maxLines = maxNameLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (character.role != null) {
            Text(
                text = character.role!!,
                color = characterTextColor(isSelected),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.secondaryItemAlpha(),
            )
        }
    }
}

@Composable
fun CharacterPortrait(character: SeriesCharacter, modifier: Modifier = Modifier) {
    val style = LocalContext.current.appGraph.uiPreferences.portraitStyle.collectAsState().value
    Portrait(
        character = character,
        shape = if (style == PortraitStyle.Circle) CircleShape else MaterialTheme.shapes.medium,
        modifier = modifier.aspectRatio(
            when (style) {
                PortraitStyle.Cropped, PortraitStyle.Full -> 3f / 4f
                PortraitStyle.Circle, PortraitStyle.Square -> 1f
            },
        ),
        contentScale = if (style == PortraitStyle.Full) ContentScale.Fit else ContentScale.Crop,
    )
}

/** The character's image over their initial, which shows while there is no image. */
@Composable
fun Portrait(
    character: SeriesCharacter,
    shape: Shape,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = remember(character.image) { mutableStateOf(false) }
        if (!loaded.value) {
            Text(
                text = character.name.take(1),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AsyncImage(
            model = character.image,
            onSuccess = { loaded.value = true },
            onError = { loaded.value = false },
            contentDescription = null,
            contentScale = contentScale,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Faces that show only the scenes of one character. Tapping the selected one shows all scenes again. */
@Composable
fun SceneCharacterFilter(
    details: SeriesDetails,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sceneCounts = remember(details) { details.scenes.flatMap { it.characterIds }.groupingBy { it }.eachCount() }
    val charactersInScenes = remember(details) { details.characters.filter { it.id in sceneCounts } }
    val selected = details.characters.find { it.id == selectedId }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            charactersInScenes.forEachIndexed { index, character ->
                val isSelected = character.id == selectedId
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .toggleable(
                            value = isSelected,
                            role = Role.Checkbox,
                            onValueChange = { onSelect(character.id.takeIf { _ -> it }) },
                        )
                        .semantics { contentDescription = character.name }
                        .then(
                            if (isSelected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .padding(5.dp),
                ) {
                    CharacterPeek(characters = charactersInScenes, index = index) {
                        Portrait(character = character, shape = CircleShape, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        if (selected != null) {
            Text(
                text = stringResource(
                    MR.strings.series_scene_character,
                    selected.name,
                    sceneCounts.getOrDefault(selected.id, 0),
                ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .secondaryItemAlpha(),
            )
        }
    }
}

fun LazyListScope.sceneItems(
    grid: Boolean,
    details: SeriesDetails,
    characterId: Long?,
    saved: SavedUi,
    getSavedItem: (SeriesScene) -> SavedItem,
    onOpenChapter: (chapterId: Long) -> Unit,
) {
    val charactersById = details.characters.associateBy { it.id }
    val scenes = details.scenes.filter { characterId == null || characterId in it.characterIds }
    entryRows(scenes, grid, { "scene-${it.id}" }) { scene ->
        val item = getSavedItem(scene)
        SceneListItem(
            scene = scene,
            characters = scene.characterIds.mapNotNull(charactersById::get),
            item = item,
            saved = saved,
            onClick = {
                // The source might not have the chapter
                if (item.chapterId != null) onOpenChapter(item.chapterId) else saved.actions.onOpen(item)
            },
            grid = grid,
        )
    }
}

@Composable
private fun SceneListItem(
    grid: Boolean,
    scene: SeriesScene,
    characters: List<SeriesCharacter>,
    item: SavedItem,
    saved: SavedUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        if (grid) {
            SceneFaces(characters = characters, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!grid) SceneFaces(characters = characters, modifier = Modifier.width(84.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.title, style = MaterialTheme.typography.titleSmall)
                if (characters.isNotEmpty()) {
                    Text(
                        text = characters.joinToString { it.name },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                val summary = listOfNotNull(scene.description, scene.tags.joinToString().ifEmpty { null })
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = if (grid) GRID_SUMMARY_LINES else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.secondaryItemAlpha(),
                    )
                }
            }
            if (!grid) SavedButtons(item = item, saved = saved)
        }
        if (grid) {
            SavedButtons(item = item, saved = saved, modifier = Modifier.padding(horizontal = 8.dp))
        }
        HorizontalDivider()
    }
}

@Composable
private fun SceneFaces(
    characters: List<SeriesCharacter>,
    modifier: Modifier = Modifier,
) {
    val hiddenCount = characters.size - MAX_FACES
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy((-14).dp),
    ) {
        characters.take(if (hiddenCount > 0) MAX_FACES - 1 else MAX_FACES).forEachIndexed { index, character ->
            CharacterPeek(characters = characters, index = index) {
                Portrait(
                    character = character,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(36.dp)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                )
            }
        }
        if (hiddenCount > 0) {
            CharacterPeek(characters = characters, index = MAX_FACES - 1) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "+${hiddenCount + 1}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** What the scenes list shows while there are no scenes to list. */
@Composable
fun SceneListStatus(
    series: MangaViewModel.SeriesState,
    onRetryClick: () -> Unit,
    onFindSeriesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (val sync = series.sync) {
            is MangaViewModel.SeriesSync.Failed -> {
                Text(text = sync.message, textAlign = TextAlign.Center)
                Button(onClick = onRetryClick) { Text(text = stringResource(MR.strings.action_retry)) }
            }
            MangaViewModel.SeriesSync.Loading if series.details == null -> CircularProgressIndicator()
            MangaViewModel.SeriesSync.NotMatched -> {
                Text(text = stringResource(MR.strings.series_not_matched), textAlign = TextAlign.Center)
                Button(onClick = onFindSeriesClick) { Text(text = stringResource(MR.strings.series_find)) }
            }
            else -> Text(text = stringResource(MR.strings.series_scenes_empty), textAlign = TextAlign.Center)
        }
    }
}

/** The description, characters and tags of a scene. */
@Composable
fun SceneContent(
    scene: SeriesScene,
    characters: List<SeriesCharacter>,
    colors: Map<Long, Color> = emptyMap(),
) {
    if (scene.description != null) {
        Text(text = scene.description!!)
    }
    characters.forEachIndexed { index, character ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CharacterPeek(characters = characters, index = index) {
                Portrait(character = character, shape = CircleShape, modifier = Modifier.size(48.dp))
            }
            colors[character.id]?.let { CharacterColorDot(it) }
            Column {
                Text(text = character.name, style = MaterialTheme.typography.titleSmall)
                if (character.role != null) {
                    Text(
                        text = character.role!!,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.secondaryItemAlpha(),
                    )
                }
            }
        }
    }
    if (scene.tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            scene.tags.forEach { AssistChip(onClick = {}, label = { Text(text = it) }) }
        }
    }
}

/** A scene in a few lines, for where several are listed together. */
@Composable
fun SceneSummary(
    scene: SeriesScene,
    characters: List<SeriesCharacter>,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SceneFaces(characters = characters, modifier = Modifier.width(84.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (characters.isNotEmpty()) {
                Text(text = characters.joinToString { it.name }, style = MaterialTheme.typography.titleSmall)
            }
            if (scene.description != null) {
                Text(text = scene.description!!, style = MaterialTheme.typography.bodyMedium)
            }
            if (scene.tags.isNotEmpty()) {
                Text(
                    text = scene.tags.joinToString(),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.secondaryItemAlpha(),
                )
            }
        }
    }
}

@Composable
fun CharacterDialog(
    character: SeriesCharacter,
    onDismissRequest: () -> Unit,
) {
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Portrait(
                character = character,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .aspectRatio(3f / 4f),
            )
            Text(text = character.name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (character.role != null) {
                Text(text = character.role!!, modifier = Modifier.secondaryItemAlpha())
            }
            if (character.description != null) {
                Text(text = character.description!!, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Names a scene by its chapters, such as Ch 12–13. */
@Composable
fun getChapterRange(): (SeriesScene) -> String {
    val context = LocalContext.current
    return remember(context) {
        { scene ->
            val start = formatChapterNumber(scene.chapterStart)
            val end = scene.chapterEnd?.takeIf { it != scene.chapterStart }?.let(::formatChapterNumber)
            if (end == null) {
                context.stringResource(MR.strings.series_scene_chapter, start)
            } else {
                context.stringResource(MR.strings.series_scene_chapters, start, end)
            }
        }
    }
}
