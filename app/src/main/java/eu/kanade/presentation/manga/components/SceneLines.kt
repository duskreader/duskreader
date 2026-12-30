package eu.kanade.presentation.manga.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.util.formatChapterNumber
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesDetails
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.min

private val CHARACTER_COLORS = listOf(
    Color(0xFF5B93E6),
    Color(0xFFE9C53F),
    Color(0xFFE8635A),
    Color(0xFF45B787),
    Color(0xFFB07BE0),
    Color(0xFFEF8D3C),
    Color(0xFFEC86BC),
    Color(0xFF3FBCCB),
    Color(0xFFA8C23F),
    Color(0xFFB0836A),
    Color(0xFF94A0B4),
    Color(0xFFD04FC4),
)

/** Bright lines fade into a light background. */
private const val LIGHT_THEME_SHADE = 0.12f

private const val DARK_TEXT_LUMINANCE = 0.18f

private val EDGE = 6.dp
private val LANE_WIDTH = 7.dp
private val LANE_SPACING = 2.dp
private val MAX_LANES_WIDTH = 56.dp
private val MIN_TOUCH_WIDTH = 28.dp
private val HELD_LANE_WIDTH = 96.dp
private val NAME_PADDING = 4.dp
private val MIN_NAME_WIDTH = 20.dp
private const val MAX_NAME_LINES = 2

@Composable
fun rememberCharacterColors(characters: List<SeriesCharacter>): Map<Long, Color> {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    return remember(characters, isLight) {
        characters.withIndex().associate { (index, character) ->
            val color = CHARACTER_COLORS[index % CHARACTER_COLORS.size]
            character.id to if (isLight) lerp(color, Color.Black, LIGHT_THEME_SHADE) else color
        }
    }
}

@Composable
fun CharacterColorDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(10.dp).background(color, CircleShape))
}

/** The lines next to a chapter list. */
@Immutable
class SceneLines(
    private val segments: Map<String, List<SceneSegment>>,
    val colors: Map<Long, Color>,
    val hold: SceneHold,
    private val grid: Boolean,
) {
    private val laneCount = segments.values.maxOfOrNull(::countLanes) ?: 0

    val laneWidth: Dp = LANE_WIDTH.coerceAtMost(MAX_LANES_WIDTH / laneCount.coerceAtLeast(1))

    /** Where the text of a row starts. In a list, all rows have room for the lines so that their texts line up. */
    fun getContentPadding(rowKey: String): Dp {
        val rowLaneCount = if (grid) countLanes(getSegments(rowKey)) else laneCount
        return if (rowLaneCount == 0) {
            16.dp
        } else {
            (EDGE + laneWidth * rowLaneCount + LANE_SPACING).coerceAtLeast(MIN_TOUCH_WIDTH)
        }
    }

    private fun countLanes(row: List<SceneSegment>): Int = row.maxOfOrNull { it.lanes.last + 1 } ?: 0

    fun getSegments(rowKey: String): List<SceneSegment> = segments[rowKey].orEmpty()
}

/** The scenes whose lines are held, shared by all their rows. */
@Stable
class SceneHold {
    var scenes by mutableStateOf(emptyList<SceneSegment>())
        private set
    var isHeld by mutableStateOf(false)
        private set

    /** How many bars there are, from the start edge. */
    val barCount: Int
        get() = scenes.sumOf { it.characters.size }

    /** Where the first bar of a scene is, or null when it isn't held. */
    fun getFirstBar(sceneId: Long): Int? {
        val index = scenes.indexOfFirst { it.scene.id == sceneId }
        return if (index < 0) null else scenes.take(index).sumOf { it.characters.size }
    }

    fun start(segments: List<SceneSegment>) {
        scenes = segments.sortedBy { it.firstLane }
        isHeld = true
    }

    /** Keeps [scenes], whose lines still have to shrink. */
    fun end() {
        isHeld = false
    }
}

/**
 * @param rows the key and chapter number of each row, without a number for the gaps between chapters.
 * @param grid whether the rows are apart from each other.
 */
@Composable
fun rememberSceneLines(
    rows: List<Pair<String, Double?>>,
    details: SeriesDetails?,
    grid: Boolean,
): SceneLines {
    val colors = rememberCharacterColors(details?.characters.orEmpty())
    val hold = remember { SceneHold() }
    return remember(rows, details, grid, colors) {
        val segments = getSceneSegments(
            chapterNumbers = rows.map { it.second },
            scenes = details?.scenes.orEmpty(),
            characters = details?.characters.orEmpty(),
        )
        SceneLines(
            segments = rows.indices.associate { index ->
                val rowSegments = segments[index]
                rows[index].first to if (grid) separate(rowSegments) else rowSegments
            },
            colors = colors,
            hold = hold,
            grid = grid,
        )
    }
}

/** Lines that end with their row and don't leave room for those of other rows. */
private fun separate(row: List<SceneSegment>): List<SceneSegment> {
    var lane = 0
    return row.sortedBy { it.firstLane }.map { segment ->
        segment.copy(firstLane = lane, isTop = true, isBottom = true).also { lane += it.characters.size }
    }
}

/**
 * The lines of a row, drawn over it. Holding them widens the lines of the whole scene and shows the names.
 *
 * @param onClick null when the lines can't be used.
 */
@Composable
fun SceneLinesOverlay(
    rowKey: String,
    lines: SceneLines,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val segments = lines.getSegments(rowKey)
    if (segments.isEmpty()) return

    val expansion = animateFloatAsState(if (lines.hold.isHeld) 1f else 0f)
    val textMeasurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.labelMedium

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barCount = lines.hold.barCount.coerceAtLeast(1)
            val edge = EDGE.toPx()
            val spacing = LANE_SPACING.toPx()
            val laneWidth = lines.laneWidth.toPx()
            val heldLaneWidth = min(HELD_LANE_WIDTH.toPx(), (size.width - edge * 2) / barCount)

            clipRect {
                segments.forEach { segment ->
                    val firstBar = lines.hold.getFirstBar(segment.scene.id)
                    val held = if (firstBar != null) expansion.value else 0f
                    val top = if (segment.isTop) spacing else -edge
                    val bottom = size.height + if (segment.isBottom) -spacing else edge
                    val width = lerp(laneWidth, heldLaneWidth, held)

                    segment.characters.forEachIndexed { index, character ->
                        val lineStart = laneWidth * (segment.firstLane + index)
                        val barStart = heldLaneWidth * ((firstBar ?: 0) + index)
                        val start = edge + lerp(lineStart, barStart, held)
                        val barSize = Size(width - spacing, bottom - top)
                        val left = if (layoutDirection ==
                            LayoutDirection.Rtl
                        ) {
                            size.width - start - barSize.width
                        } else {
                            start
                        }
                        val color = lines.colors.getValue(character.id)
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, top),
                            size = barSize,
                            cornerRadius = CornerRadius(min(barSize.width / 2, edge)),
                        )
                        if (held > 0f) {
                            drawName(
                                name = character.name,
                                textMeasurer = textMeasurer,
                                style = textStyle,
                                left = left,
                                width = barSize.width,
                                fullWidth = heldLaneWidth - spacing,
                                barColor = color,
                                alpha = held,
                            )
                        }
                    }
                }
            }
        }
        if (onClick != null) {
            LinesTouchArea(
                segments = segments,
                hold = lines.hold,
                width = lines.getContentPadding(rowKey),
                onClick = onClick,
            )
        }
    }
}

private fun DrawScope.drawName(
    name: String,
    textMeasurer: TextMeasurer,
    style: TextStyle,
    left: Float,
    width: Float,
    fullWidth: Float,
    barColor: Color,
    alpha: Float,
) {
    val padding = NAME_PADDING.toPx()
    if (fullWidth - padding * 2 < MIN_NAME_WIDTH.toPx()) return
    val text = textMeasurer.measure(
        text = name,
        style = style,
        overflow = TextOverflow.Ellipsis,
        maxLines = MAX_NAME_LINES,
        constraints = Constraints(maxWidth = (fullWidth - padding * 2).toInt()),
    )
    clipRect(left = left, right = left + width) {
        drawText(
            textLayoutResult = text,
            color = if (barColor.luminance() > DARK_TEXT_LUMINANCE) Color.Black else Color.White,
            topLeft = Offset(left + padding, (size.height - text.size.height) / 2),
            alpha = alpha,
        )
    }
}

@Composable
private fun LinesTouchArea(
    segments: List<SceneSegment>,
    hold: SceneHold,
    width: Dp,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val currentSegments by rememberUpdatedState(segments)
    val currentOnClick by rememberUpdatedState(onClick)
    val getChapterRange = getChapterRange()
    val description = segments.joinToString("\n") { segment ->
        "${getChapterRange(segment.scene)}: ${segment.characters.joinToString { it.name }}"
    }

    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick {
                    currentOnClick()
                    true
                }
            }
            .pointerInput(hold) {
                detectTapGestures(
                    onPress = {
                        try {
                            awaitRelease()
                        } finally {
                            hold.end()
                        }
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        hold.start(currentSegments)
                    },
                    onTap = { currentOnClick() },
                )
            },
    )
}

/** The scenes a chapter is part of, with the colours their characters have in the chapter list. */
@Composable
fun ChapterScenesSheet(
    chapterNumber: Double,
    details: SeriesDetails,
    onOpenChapterClick: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val getChapterRange = getChapterRange()
    val colors = rememberCharacterColors(details.characters)
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            details.scenes.filter { chapterNumber in it }.sortedBy { it.chapterStart }.forEach { scene ->
                Text(text = getChapterRange(scene), style = MaterialTheme.typography.headlineSmall)
                SceneContent(
                    scene = scene,
                    characters = details.characters.filter { it.id in scene.characterIds },
                    colors = colors,
                )
            }
            Button(onClick = onOpenChapterClick, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(MR.strings.series_open_chapter, formatChapterNumber(chapterNumber)))
            }
        }
    }
}
