package mihon.feature.saved.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.util.LEGACY_STORAGE_PERMISSION
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.hasLegacyStoragePermission
import kotlinx.coroutines.launch
import mihon.domain.saved.model.ChapterScreenshot
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Book
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Crop
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Share
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.abs
import kotlin.math.max

private val BarColor = Color.Black.copy(alpha = 0.6f)
private val EditorSpring = spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)

/**
 * Shows [screenshots] full screen. The open one grows out of its slot, and goes back into it when it is dragged up or
 * down.
 */
@Composable
fun ScreenshotViewer(
    screenshots: List<ChapterScreenshot>,
    initialId: Long,
    slots: ScreenshotSlots,
    onDismissRequest: () -> Unit,
) {
    var isClosing by remember { mutableStateOf(false) }
    var isEditing by rememberSaveable { mutableStateOf(false) }
    Dialog(
        onDismissRequest = { if (isEditing) isEditing = false else isClosing = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val viewModel = metroViewModel<ScreenshotViewerViewModel>()
        val currentScreenshots by rememberUpdatedState(screenshots)
        val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
        val pagerState = rememberPagerState(
            initialPage = screenshots.indexOfFirst { it.id == initialId }.coerceAtLeast(0),
        ) { currentScreenshots.size }
        val current = screenshots[pagerState.currentPage.coerceIn(screenshots.indices)]

        var hasOpened by rememberSaveable { mutableStateOf(false) }
        val transition = remember { SlotTransition(isOpen = hasOpened) }
        var showBars by rememberSaveable { mutableStateOf(false) }
        var showDeleteDialog by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (hasOpened) return@LaunchedEffect
            transition.slot = slots.getBounds(initialId)
            transition.slotCorner = slots.corner
            slots.openId = initialId
            // Composing the window takes longer than a frame, which would be cut from the animation
            repeat(2) { withFrameNanos {} }
            transition.open()
            hasOpened = true
            showBars = true
        }
        LaunchedEffect(current.id) {
            slots.openId = current.id
            slots.scrollTo(current.id)
        }
        LaunchedEffect(isClosing) {
            if (!isClosing) return@LaunchedEffect
            showBars = false
            transition.slot = slots.getBounds(current.id)
            transition.close()
            slots.openId = null
            // The slot has to be filled before the window is gone
            repeat(2) { withFrameNanos {} }
            currentOnDismissRequest()
        }
        DisposableEffect(slots) { onDispose { slots.openId = null } }
        ViewerWindow(showSystemBars = showBars || !hasOpened || isClosing)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { transition.setView(it.positionOnScreen(), it.size.toSize()) }
                .drawBehind { drawRect(Color.Black, alpha = transition.backgroundAlpha) },
        ) {
            HorizontalPager(
                state = pagerState,
                key = { currentScreenshots[it].id },
                pageSpacing = 16.dp,
                userScrollEnabled = !isClosing,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val screenshot = currentScreenshots.getOrNull(page) ?: return@HorizontalPager
                ZoomableImage(
                    screenshot = screenshot,
                    isCurrent = page == pagerState.currentPage && !isClosing,
                    onImageSize = { transition.imageSizes[screenshot.id] = it },
                    onTap = { if (!isClosing) showBars = !showBars },
                    onDrag = {
                        if (!isClosing) {
                            showBars = false
                            scope.launch { transition.drag(it) }
                        }
                    },
                    onDragEnd = { velocity ->
                        if (transition.shouldClose(velocity)) {
                            isClosing = true
                        } else if (!isClosing) {
                            scope.launch { transition.springBack() }
                        }
                    },
                    modifier = Modifier.graphicsLayer {
                        if (page == pagerState.currentPage) with(transition) { place(screenshot.id) }
                    },
                )
            }

            AnimatedVisibility(
                visible = showBars && !isEditing,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                TopBar(
                    title = getTitle(current, viewModel),
                    position = stringResource(
                        MR.strings.image_position,
                        pagerState.currentPage + 1,
                        screenshots.size,
                    ),
                    onClose = { isClosing = true },
                )
            }
            AnimatedVisibility(
                visible = showBars && !isEditing,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val requestStoragePermission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { isGranted -> if (isGranted) viewModel.save(context, current) }
                BottomBar(
                    onOpenChapter = if (current.hasChapter) ({ viewModel.openChapter(context, current) }) else null,
                    onEdit = { isEditing = true },
                    onShare = { viewModel.share(context, current) },
                    onSave = {
                        if (context.hasLegacyStoragePermission()) {
                            viewModel.save(context, current)
                        } else {
                            requestStoragePermission.launch(LEGACY_STORAGE_PERMISSION)
                        }
                    },
                    onDelete = { showDeleteDialog = true },
                )
            }

            AnimatedVisibility(
                visible = isEditing,
                enter = fadeIn(EditorSpring) + scaleIn(EditorSpring, initialScale = 0.94f),
                exit = fadeOut(EditorSpring) + scaleOut(EditorSpring, targetScale = 0.94f),
            ) {
                ImageEditor(
                    screenshot = current,
                    onSave = {
                        viewModel.edit(current, it)
                        isEditing = false
                    },
                    onClose = { isEditing = false },
                )
            }
        }

        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                text = { Text(text = stringResource(MR.strings.saved_delete_image)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteDialog = false
                            if (screenshots.size == 1) onDismissRequest()
                            viewModel.delete(current)
                        },
                    ) {
                        Text(text = stringResource(MR.strings.action_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false }) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                },
            )
        }
    }
}

@Composable
private fun getTitle(screenshot: ChapterScreenshot, viewModel: ScreenshotViewerViewModel): String {
    var title by remember { mutableStateOf("") }
    LaunchedEffect(screenshot.mangaId) { title = viewModel.getTitle(screenshot.mangaId) }
    if (!screenshot.hasChapter) return title
    val chapter = formatChapterNumber(screenshot.chapterNumber)
    val position = screenshot.position ?: return stringResource(MR.strings.image_title, title, chapter)
    return stringResource(MR.strings.image_title_page, title, chapter, position.page + 1)
}

/** Leaves the animations to the viewer, and hides the bars of the system together with its own. */
@Composable
private fun ViewerWindow(showSystemBars: Boolean) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val controller = remember(window) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(window) {
        window.setDimAmount(0f)
        window.setWindowAnimations(0)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {}
    }
    LaunchedEffect(controller, showSystemBars) {
        if (showSystemBars) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopBar(
    title: String,
    position: String,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BarColor)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Close,
                contentDescription = stringResource(MR.strings.action_close),
                tint = Color.White,
            )
        }
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        Text(
            text = position,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(end = 8.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomBar(
    onOpenChapter: (() -> Unit)?,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BarColor)
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (onOpenChapter != null) {
            BarButton(
                title = stringResource(MR.strings.image_open_chapter),
                icon = MaterialSymbols.Rounded.Book,
                onClick = onOpenChapter,
            )
        }
        BarButton(
            title = stringResource(MR.strings.action_edit),
            icon = MaterialSymbols.Rounded.Crop,
            onClick = onEdit,
        )
        BarButton(
            title = stringResource(MR.strings.action_share),
            icon = MaterialSymbols.Rounded.Share,
            onClick = onShare,
        )
        BarButton(
            title = stringResource(MR.strings.action_save),
            icon = MaterialSymbols.Rounded.Save,
            onClick = onSave,
        )
        BarButton(
            title = stringResource(MR.strings.action_delete),
            icon = MaterialSymbols.Rounded.Delete,
            onClick = onDelete,
        )
    }
}

@Composable
private fun BarButton(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Color.White)
        Text(text = title, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

/** Where an image is between its slot and the full screen. */
@Stable
private class SlotTransition(isOpen: Boolean) {

    /** 0 while the image is in its slot, and 1 while it is full screen. */
    private val progress = Animatable(if (isOpen) 1f else 0f)
    private val drag = Animatable(Offset.Zero, Offset.VectorConverter)

    private var viewPosition = Offset.Zero
    private var viewSize by mutableStateOf(Size.Zero)

    /** The sizes the images have full screen, by their id. */
    val imageSizes = mutableStateMapOf<Long, Size>()

    /** On the screen, or null when the image isn't in sight there. It fades then. */
    var slot by mutableStateOf<Rect?>(null)
    var slotCorner by mutableStateOf(0.dp)

    val backgroundAlpha: Float
        get() {
            val dragged = if (viewSize.height > 0) abs(drag.value.y) / (viewSize.height * 0.6f) else 0f
            return (progress.value * (1f - dragged)).coerceIn(0f, 1f)
        }

    fun setView(position: Offset, size: Size) {
        viewPosition = position
        viewSize = size
    }

    suspend fun open() {
        progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 260f))
    }

    suspend fun close() {
        // Without a bounce, which would make the image smaller than its slot
        progress.animateTo(0f, spring(Spring.DampingRatioNoBouncy, stiffness = 320f))
    }

    suspend fun drag(change: Offset) = drag.snapTo(drag.value + change)

    suspend fun springBack() {
        drag.animateTo(Offset.Zero, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
    }

    /** Whether the drag is long or fast enough, and not on its way back. */
    fun shouldClose(velocity: Offset): Boolean {
        val distance = drag.value.y
        val isFast = abs(velocity.y) > viewSize.height * 0.7f
        if (isFast) return velocity.y * distance > 0
        return abs(distance) > viewSize.height * 0.12f
    }

    fun GraphicsLayerScope.place(id: Long) {
        val fraction = progress.value
        if (fraction == 1f && drag.value == Offset.Zero) return
        val image = imageSizes[id] ?: viewSize
        val draggedScale = 1f - (abs(drag.value.y) / viewSize.height).coerceAtMost(1f) * 0.45f

        val slotBounds = slot
        if (slotBounds == null) {
            alpha = fraction
            scaleX = draggedScale * lerp(0.8f, 1f, fraction)
            scaleY = scaleX
            translationX = drag.value.x
            translationY = drag.value.y
            return
        }
        // Like in the slot, which the image fills
        val slotScale = max(slotBounds.width / image.width, slotBounds.height / image.height)
        val slotOffset = slotBounds.center - viewPosition - viewSize.center
        val newScale = lerp(slotScale, draggedScale, fraction)
        val visible = lerp(slotBounds.size / slotScale, image, fraction)
        val corner = lerp(slotCorner.toPx() / slotScale, 0f, fraction).coerceAtLeast(0f)
        scaleX = newScale
        scaleY = newScale
        val offset = lerp(slotOffset, drag.value, fraction)
        translationX = offset.x
        translationY = offset.y
        clip = true
        shape = GenericShape { size, _ ->
            val bounds = Rect(size.center - visible.center, visible)
            addRoundRect(RoundRect(bounds, CornerRadius(corner)))
        }
    }
}
