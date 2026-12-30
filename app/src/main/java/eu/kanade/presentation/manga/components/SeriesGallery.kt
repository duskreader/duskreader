package eu.kanade.presentation.manga.components

import android.graphics.Color
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kevinnzou.web.AccompanistWebViewClient
import com.kevinnzou.web.LoadingState
import com.kevinnzou.web.WebView
import com.kevinnzou.web.rememberWebViewState
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.tachiyomi.ui.manga.SeriesGalleryViewModel
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import mihon.domain.adblock.model.AdHosts
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** Skips the header of the page, which repeats what the entry screen already shows. False until the page has loaded. */
private const val SCROLL_TO_IMAGES = """
    (() => {
        const images = document.querySelector('main a[href="' + location.pathname + '"]');
        if (!images || document.readyState !== 'complete') return false;
        images.scrollIntoView();
        return true;
    })()
"""

/**
 * The gallery page of the series, since the API doesn't have the images and the website only lets browsers in.
 *
 * Keep it in the composition while it isn't [visible], so that the page is still there when it's opened again. The page
 * only starts to load once it's visible for the first time.
 */
@Composable
fun SeriesGallery(details: SeriesDetails, visible: Boolean, modifier: Modifier = Modifier) {
    val viewModel = metroViewModel<SeriesGalleryViewModel>()
    val adHosts by viewModel.blockedHosts.collectAsStateWithLifecycle()

    key(details.galleryUrl) {
        var wasOpened by remember { mutableStateOf(visible) }
        var hasCrashed by remember { mutableStateOf(false) }
        LaunchedEffect(visible) {
            if (visible) wasOpened = true
        }

        Box(
            // Hidden pages would otherwise still take the touches meant for the tab below
            modifier = modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (visible) placeable.place(0, 0)
                }
            },
        ) {
            val blockedHosts = adHosts
            when {
                !wasOpened -> Unit
                hasCrashed -> {
                    Button(onClick = { hasCrashed = false }, modifier = Modifier.align(Alignment.Center)) {
                        Text(text = stringResource(MR.strings.action_retry))
                    }
                }
                blockedHosts == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else -> {
                    GalleryPage(
                        url = details.galleryUrl,
                        blockedHosts = blockedHosts,
                        visible = visible,
                        onCrash = { hasCrashed = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryPage(
    url: String,
    blockedHosts: AdHosts,
    visible: Boolean,
    onCrash: () -> Unit,
) {
    val state = rememberWebViewState(url = url)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var isReady by remember { mutableStateOf(false) }
    val client = remember(blockedHosts) {
        GalleryClient(blockedHosts = blockedHosts, onReady = { isReady = true }, onCrash = onCrash)
    }

    LaunchedEffect(webView, visible) {
        if (visible) webView?.onResume() else webView?.onPause()
    }

    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
        ) {
            Text(
                text = stringResource(MR.strings.series_gallery_source),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    isReady = false
                    webView?.reloadWithoutCache()
                },
                enabled = isReady,
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Refresh,
                    contentDescription = stringResource(MR.strings.action_webview_refresh),
                )
            }
        }
        // Web pages draw over the whole screen for a moment while they start, unless they're clipped
        Box(modifier = Modifier.clipToBounds()) {
            WebView(
                state = state,
                modifier = Modifier.fillMaxSize(),
                captureBackPresses = visible,
                onCreated = {
                    it.setDefaultSettings()
                    it.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                    it.setBackgroundColor(Color.TRANSPARENT)
                    webView = it
                },
                onDispose = { it.destroy() },
                client = client,
            )
            if (!isReady) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    val loadingState = state.loadingState
                    if (loadingState is LoadingState.Loading) {
                        LinearProgressIndicator(
                            progress = { loadingState.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/**
 * Replaces everything that the page has in the cache. A WebView can only clear the cache of all pages at once, so this
 * keeps skipping the cache until the page is closed, for the images that only load while scrolling.
 */
private fun WebView.reloadWithoutCache() {
    settings.cacheMode = WebSettings.LOAD_NO_CACHE
    reload()
}

private class GalleryClient(
    private val blockedHosts: AdHosts,
    private val onReady: () -> Unit,
    private val onCrash: () -> Unit,
) : AccompanistWebViewClient() {

    private val websiteHost = SeriesDetails.WEBSITE_URL.toUri().host

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        showImages(view, attempts = 20)
    }

    private fun showImages(view: WebView, attempts: Int) {
        view.evaluateJavascript(SCROLL_TO_IMAGES) { hasScrolled ->
            if (hasScrolled == "true" || attempts == 0) {
                onReady()
            } else {
                view.postDelayed({ showImages(view, attempts - 1) }, 250)
            }
        }
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val isAd = !request.isForMainFrame && request.url.host.orEmpty() in blockedHosts
        return if (isAd) WebResourceResponse("text/plain", "utf-8", "".byteInputStream()) else null
    }

    // Taps on ads would otherwise replace the gallery
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        return request?.isForMainFrame == true && request.url.host != websiteHost
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        // Not handling it kills the app along with the page
        onCrash()
        return true
    }
}
