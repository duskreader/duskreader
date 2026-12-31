package mihon.feature.saved.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import androidx.core.net.toUri
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.ImageEdit
import mihon.feature.pagecrop.CropArea
import mihon.feature.pagecrop.PageCropState
import mihon.feature.saved.image.EditHistory
import mihon.feature.saved.image.SavedImageDecoder
import mihon.feature.saved.image.findContent
import mihon.feature.saved.image.toArea
import mihon.feature.saved.image.toImageEdit
import mihon.icons.custommaterialsymbols.CustomMaterialSymbols
import mihon.icons.custommaterialsymbols.rounded.Flip
import mihon.icons.custommaterialsymbols.rounded.Redo
import mihon.icons.custommaterialsymbols.rounded.Restart
import mihon.icons.custommaterialsymbols.rounded.TrimBorders
import mihon.icons.custommaterialsymbols.rounded.Undo
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Crops and flips [screenshot], starting from what the user did to it before. */
@Composable
fun ImageEditor(
    screenshot: ChapterScreenshot,
    onSave: (ImageEdit) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var history by rememberSaveable(stateSaver = HistorySaver) {
        mutableStateOf(EditHistory(listOf(screenshot.edit)))
    }
    var editing by remember { mutableStateOf<EditedPicture?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            val bitmap = withContext(Dispatchers.IO) {
                SavedImageDecoder.open(context, screenshot.uri!!.toUri(), ImageEdit.None)
                    .use { it.decodeWithin(maxPixels = 12_000_000, maxSide = 8192) }
            }
            editing = EditedPicture(bitmap, history.current, scope)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            failed = true
        }
    }
    val picture = editing

    fun show(newHistory: EditHistory) {
        history = newHistory
        picture?.show(newHistory.current)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Keeps touches from the viewer below
            .pointerInput(Unit) {}
            .systemBarsPadding(),
    ) {
        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Close,
                    contentDescription = stringResource(MR.strings.action_close),
                    tint = Color.White,
                )
            }
            Text(
                text = stringResource(MR.strings.image_edit),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )
            TextButton(
                onClick = { onSave(history.current) },
                enabled = picture != null,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color.White,
                    disabledContentColor = Color.White.copy(alpha = 0.35f),
                ),
            ) {
                Text(text = stringResource(MR.strings.action_save))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds(),
        ) {
            if (picture != null) {
                Picture(picture, onChange = { history = history.add(it) }, getCurrent = { history.current })
            }
            if (failed) {
                Text(
                    text = stringResource(MR.strings.image_missing),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val isReady = picture != null
            EditorButton(
                title = stringResource(MR.strings.action_undo),
                icon = CustomMaterialSymbols.Rounded.Undo,
                enabled = isReady && history.canUndo,
                onClick = { show(history.undo()) },
            )
            EditorButton(
                title = stringResource(MR.strings.action_redo),
                icon = CustomMaterialSymbols.Rounded.Redo,
                enabled = isReady && history.canRedo,
                onClick = { show(history.redo()) },
            )
            EditorButton(
                title = stringResource(MR.strings.image_flip),
                icon = CustomMaterialSymbols.Rounded.Flip,
                enabled = isReady,
                onClick = { show(history.add(history.current.copy(isFlipped = !history.current.isFlipped))) },
            )
            EditorButton(
                title = stringResource(MR.strings.image_trim),
                icon = CustomMaterialSymbols.Rounded.TrimBorders,
                enabled = isReady,
                onClick = {
                    scope.launch {
                        val edit = history.current
                        val trimmed = picture?.trim(edit)
                        when {
                            trimmed == null || trimmed == edit -> context.toast(MR.strings.image_no_borders)
                            // Something else was done in the meantime
                            history.current == edit -> show(history.add(trimmed))
                        }
                    }
                },
            )
            EditorButton(
                title = stringResource(MR.strings.image_original),
                icon = CustomMaterialSymbols.Rounded.Restart,
                enabled = isReady && history.current != ImageEdit.None,
                onClick = { show(history.add(ImageEdit.None)) },
            )
        }
    }
}

/** Keeps the corners inside of the screen, away from the back gesture. */
private val EditorMargin = 24.dp

private val HistorySaver = listSaver<EditHistory, Float>(
    save = { it.save() },
    restore = { EditHistory.restore(it) },
)

@Composable
private fun EditorButton(title: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(text = title) } },
        state = rememberTooltipState(),
        focusable = false,
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = Color.White,
                disabledContentColor = Color.White.copy(alpha = 0.35f),
            ),
        ) {
            Icon(imageVector = icon, contentDescription = title)
        }
    }
}

@Composable
private fun Picture(picture: EditedPicture, onChange: (ImageEdit) -> Unit, getCurrent: () -> ImageEdit) {
    val image = remember(picture) { picture.bitmap.asImageBitmap() }
    val crop = picture.crop
    val margin = with(LocalDensity.current) { EditorMargin.toPx() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { crop.setViewSize(Size(it.width - margin * 2, it.height - margin * 2)) }
            .graphicsLayer {
                rotationY = picture.turn.value
                cameraDistance = 16 * density
            },
    ) {
        if (!crop.isReady) return@Box
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(EditorMargin),
        ) {
            val topLeft = crop.toView(Offset.Zero)
            val bottomRight = crop.toView(Offset(picture.size.width, picture.size.height))
            scale(
                scaleX = if (picture.isFlipped) -1f else 1f,
                scaleY = 1f,
                pivot = Rect(topLeft, bottomRight).center,
            ) {
                drawImage(
                    image = image,
                    dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                    dstSize = IntSize(
                        width = (bottomRight.x - topLeft.x).roundToInt(),
                        height = (bottomRight.y - topLeft.y).roundToInt(),
                    ),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
        CropArea(
            state = crop,
            margin = EditorMargin,
            onStart = picture::hold,
            onEnd = { changed ->
                if (changed) onChange(picture.getEdit())
                picture.release(isChanged = changed, edit = getCurrent())
            },
        )
    }
}

/** The whole image in the editor, and how it moves from one edit to another. */
@Stable
private class EditedPicture(val bitmap: Bitmap, edit: ImageEdit, private val scope: CoroutineScope) {

    val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
    val crop = PageCropState(edit.toArea(size)).apply { setImageSize(size, 0f, 1f, 1f) }

    /** In degrees. */
    val turn = Animatable(0f)

    var isFlipped by mutableStateOf(edit.isFlipped)
        private set

    private var animation: Job? = null
    private var wasInterrupted = false

    fun getEdit(): ImageEdit = crop.getPageArea().toImageEdit(size, isFlipped)

    fun show(edit: ImageEdit) {
        animation?.cancel()
        animation = scope.launch {
            if (isFlipped != edit.isFlipped) {
                turn.animateTo(90f, spring(Spring.DampingRatioNoBouncy, stiffness = 900f, visibilityThreshold = 2f))
                crop.mirror()
                isFlipped = edit.isFlipped
                turn.snapTo(-90f)
            }
            launch { crop.animateTo(edit.toArea(size)) }
            turn.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
        }
    }

    /** Leaves everything where it is on its way, under the finger. */
    fun hold() {
        wasInterrupted = animation?.isActive == true
        animation?.cancel()
    }

    /** Finishes what [hold] interrupted, unless the finger picked another part. */
    fun release(isChanged: Boolean, edit: ImageEdit) {
        if (!wasInterrupted) return
        wasInterrupted = false
        if (isChanged) animation = scope.launch { turn.animateTo(0f) } else show(edit)
    }

    /** Takes the plain borders off what [edit] keeps, or returns null when it is plain all over. */
    suspend fun trim(edit: ImageEdit): ImageEdit? = withContext(Dispatchers.Default) {
        val area = edit.copy(isFlipped = false).toArea(size)
        val left = area.left.roundToInt().coerceIn(0, bitmap.width - 1)
        val top = area.top.roundToInt().coerceIn(0, bitmap.height - 1)
        val width = area.width.roundToInt().coerceIn(1, bitmap.width - left)
        val height = area.height.roundToInt().coerceIn(1, bitmap.height - top)
        val part = Bitmap.createBitmap(bitmap, left, top, width, height)
        val shrink = sqrt(width.toFloat() * height / MAX_TRIM_PIXELS).coerceAtLeast(1f)
        val small = part.scale(
            width = (width / shrink).roundToInt().coerceAtLeast(1),
            height = (height / shrink).roundToInt().coerceAtLeast(1),
        )
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val content = findContent(pixels, small.width, small.height) ?: return@withContext null
        Rect(
            left = left + content.left * shrink,
            top = top + content.top * shrink,
            right = left + content.right * shrink,
            bottom = top + content.bottom * shrink,
        ).toImageEdit(size, isFlipped = false).copy(isFlipped = edit.isFlipped)
    }

    private companion object {
        const val MAX_TRIM_PIXELS = 1_500_000
    }
}
