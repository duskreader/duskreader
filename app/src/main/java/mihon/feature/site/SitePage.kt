package mihon.feature.site

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.toast
import logcat.LogPriority
import mihon.domain.adblock.model.AdHosts
import mihon.domain.pornhwadb.model.SeriesDetails
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR

/**
 * A page of the Pornhwa Database website that outlives the screen it's shown on, so that it's still there when the user
 * comes back to it.
 */
class SitePage(
    private val appContext: Context,
    private val startUrl: String,
    private val blockedHosts: AdHosts,
) {

    /** Pages need the activity for their dialogs, but can't hold on to it after the screen is closed. */
    private val webViewContext = MutableContextWrapper(appContext)

    /** The page itself, below the window it opened, such as one to sign in with. */
    private var mainView: WebView? = null
    private var windowView: WebView? = null

    var view by mutableStateOf<WebView?>(null)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var hasFailed by mutableStateOf(false)
        private set

    var onChooseFiles: ((Intent) -> Unit)? = null
    private var filesCallback: ValueCallback<Array<Uri>>? = null

    val url: String
        get() = mainView?.url ?: startUrl

    fun attach(activity: Context) {
        webViewContext.baseContext = activity
        if (mainView == null) open()
        view?.onResume()
    }

    fun detach() {
        // Otherwise a sign-in is lost when the app is closed shortly after
        CookieManager.getInstance().flush()
        view?.onPause()
        view?.removeFromParent()
        webViewContext.baseContext = appContext
        onChooseFiles = null
    }

    fun close() {
        chooseFiles(null)
        windowView?.destroy()
        mainView?.destroy()
        windowView = null
        mainView = null
        view = null
    }

    fun goBack() {
        val current = view ?: return
        when {
            current.canGoBack() -> current.goBack()
            current == windowView -> closeWindow()
        }
        updateCanGoBack()
    }

    fun reload() {
        if (mainView == null) {
            open()
            return
        }
        hasFailed = false
        view?.reload()
    }

    fun goHome() {
        closeWindow()
        hasFailed = false
        mainView?.loadUrl(SeriesDetails.WEBSITE_URL)
    }

    fun chooseFiles(uris: Array<Uri>?) {
        filesCallback?.onReceiveValue(uris)
        filesCallback = null
    }

    private fun open() {
        hasFailed = false
        mainView = createView().also {
            view = it
            it.loadUrl(startUrl)
        }
    }

    // The website needs scripts, and it's the only one that is opened here apart from those to sign in with
    @SuppressLint("SetJavaScriptEnabled")
    private fun createView(): WebView = WebView(webViewContext).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setDefaultSettings()
        webViewClient = Client()
        webChromeClient = ChromeClient()
        setDownloadListener { url, _, _, _, _ ->
            if (url.toUri().isWebPage) {
                openOutside(url.toUri())
            } else {
                context.toast(MR.strings.site_download_unsupported)
            }
        }
    }

    private fun closeWindow() {
        val window = windowView ?: return
        windowView = null
        view = mainView
        window.removeFromParent()
        window.destroy()
        view?.onResume()
        updateCanGoBack()
    }

    private fun updateCanGoBack() {
        canGoBack = windowView != null || mainView?.canGoBack() == true
    }

    private fun openOutside(uri: Uri) = webViewContext.openInBrowser(uri)

    private inner class Client : WebViewClient() {

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            progress = 0f
            hasFailed = false
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) = updateCanGoBack()

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) hasFailed = true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val isAd = !request.isForMainFrame && request.url.host.orEmpty() in blockedHosts
            return if (isAd) WebResourceResponse("text/plain", "utf-8", "".byteInputStream()) else null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            if (!request.isForMainFrame || uri.scheme == "about") return false
            if (uri.isWebPage && uri.isOpenedHere) return false

            // Ads open pages on their own, only the user opens links
            if (uri.isWebPage && request.hasGesture() && uri.host.orEmpty() !in blockedHosts) openOutside(uri)
            if (view == windowView && view.url == null) closeWindow()
            return true
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // Not handling it kills the app along with the page
            logcat(LogPriority.ERROR) { "Website renderer gone, crashed=${detail.didCrash()}" }
            mainView?.removeFromParent()
            windowView?.removeFromParent()
            close()
            hasFailed = true
            canGoBack = false
            return true
        }
    }

    private inner class ChromeClient : WebChromeClient() {

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress = newProgress / 100f
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            if (!isUserGesture) return false
            closeWindow()
            val window = createView()
            windowView = window
            this@SitePage.view = window
            updateCanGoBack()
            (resultMsg.obj as WebView.WebViewTransport).webView = window
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) {
            if (window == windowView) closeWindow()
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean {
            // Pages can't ask for files again before they got an answer
            chooseFiles(null)
            val chooseFiles = onChooseFiles ?: return false
            filesCallback = filePathCallback
            try {
                chooseFiles(fileChooserParams.createIntent())
            } catch (e: ActivityNotFoundException) {
                logcat(LogPriority.WARN, e)
                chooseFiles(null)
                webViewContext.toast(MR.strings.no_app_found)
            }
            return true
        }
    }

    companion object {
        private val WEBSITE_HOST = SeriesDetails.WEBSITE_URL.toUri().host.orEmpty()

        /** Signing in with another account goes through these, and wouldn't reach the app from a browser. */
        private val SIGN_IN_HOSTS = setOf(
            "accounts.google.com",
            "appleid.apple.com",
            "discord.com",
        )

        private val Uri.isWebPage: Boolean
            get() = scheme == "https" || scheme == "http"

        private val Uri.isOpenedHere: Boolean
            get() {
                val host = host.orEmpty().lowercase()
                return host == WEBSITE_HOST || host.endsWith(".$WEBSITE_HOST") || host in SIGN_IN_HOSTS
            }

        fun parseFiles(resultCode: Int, data: Intent?): Array<Uri>? {
            if (resultCode != Activity.RESULT_OK) return null
            return WebChromeClient.FileChooserParams.parseResult(resultCode, data)
        }

        private fun WebView.removeFromParent() {
            (parent as? ViewGroup)?.removeView(this)
        }
    }
}
