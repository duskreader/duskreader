package eu.kanade.tachiyomi.ui.reader

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.core.graphics.createBitmap
import androidx.core.view.descendants
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun rememberPageCapture(): PageCapture {
    val layer = rememberGraphicsLayer()
    return remember(layer) { PageCapture(layer) }
}

/**
 * Takes a picture of the viewer alone, without the bars, filters and buttons above it. As it never leaves the app's own
 * drawing, it also works while the system isn't allowed to take screenshots.
 */
class PageCapture(private val layer: GraphicsLayer) {

    private var isRecording by mutableStateOf(false)

    /** Goes on the viewer, with the [background] that is behind it. */
    fun Modifier.captured(background: Color): Modifier = drawWithContent {
        if (!isRecording) {
            drawContent()
            return@drawWithContent
        }
        layer.record {
            drawRect(background)
            this@drawWithContent.drawContent()
        }
        drawLayer(layer)
    }

    /** Needs a frame clock. [root] is any view above the viewer. */
    suspend fun capture(root: ViewGroup): Bitmap {
        // What the GPU viewer draws isn't part of the view that holds it
        when (val surface = root.descendants.firstOrNull { it.isShown && (it is SurfaceView || it is TextureView) }) {
            is SurfaceView -> return surface.copyPixels()
            is TextureView -> return surface.bitmap ?: throw IOException("Nothing drawn yet")
        }
        isRecording = true
        try {
            // The first frame can be under way already, so only the second is sure to be recorded
            repeat(2) { withFrameNanos {} }
            return layer.toImageBitmap().asAndroidBitmap()
        } finally {
            isRecording = false
        }
    }
}

private suspend fun SurfaceView.copyPixels(): Bitmap = suspendCancellableCoroutine { continuation ->
    val bitmap = createBitmap(width, height)
    PixelCopy.request(
        this,
        bitmap,
        { result ->
            if (result == PixelCopy.SUCCESS) {
                continuation.resume(bitmap)
            } else {
                continuation.resumeWithException(IOException("Copying the page failed with $result"))
            }
        },
        Handler(Looper.getMainLooper()),
    )
}
