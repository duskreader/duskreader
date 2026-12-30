package mihon.feature.site

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.WebViewUtil
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.openInBrowser
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction

/** The Pornhwa Database website, where the user can be signed in with their own account. */
@Composable
fun SiteScreen(url: String? = null, navigateUp: (() -> Unit)? = null) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { (context as? MainActivity)?.ready = true }

    val isSupported = remember { WebViewUtil.supportsWebView(context) }
    val viewModel = if (isSupported) {
        assistedMetroViewModel<SiteViewModel, SiteViewModel.Factory>(key = "site-$url") { create(url) }
    } else {
        null
    }
    val page = viewModel?.page?.collectAsStateWithLifecycle()?.value

    BackHandler(enabled = page?.canGoBack == true) { page?.goBack() }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.pornhwadb),
                navigateUp = navigateUp,
                actions = { if (page != null) SiteActions(page) },
            )
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .imePadding()
                // Web pages draw over the whole screen for a moment while they start, unless they're clipped
                .clipToBounds(),
        ) {
            when {
                !isSupported -> EmptyScreen(MR.strings.information_webview_required)
                page == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else -> PageContent(page)
            }
        }
    }
}

@Composable
private fun SiteActions(page: SitePage) {
    val context = LocalContext.current
    AppBarActions(
        listOf(
            AppBar.Action(
                title = stringResource(MR.strings.action_webview_refresh),
                icon = MaterialSymbols.Rounded.Refresh,
                onClick = page::reload,
            ),
            AppBar.OverflowAction(
                title = stringResource(MR.strings.site_home),
                onClick = page::goHome,
            ),
            AppBar.OverflowAction(
                title = stringResource(MR.strings.action_open_in_browser),
                onClick = { context.openInBrowser(page.url) },
            ),
        ),
    )
}

@Composable
private fun PageContent(page: SitePage) {
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        page.chooseFiles(SitePage.parseFiles(it.resultCode, it.data))
    }
    DisposableEffect(page) {
        page.attach(context)
        page.onChooseFiles = filePicker::launch
        onDispose { page.detach() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val view = page.view
        if (view != null) {
            key(view) {
                AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
            }
        }
        if (page.hasFailed) {
            EmptyScreen(
                stringRes = if (context.isOnline()) MR.strings.site_error else MR.strings.exception_offline,
                modifier = Modifier.background(MaterialTheme.colorScheme.background),
                actions = listOf(
                    EmptyScreenAction(
                        stringRes = MR.strings.action_retry,
                        icon = MaterialSymbols.Rounded.Refresh,
                        onClick = page::reload,
                    ),
                ),
            )
        } else if (page.progress < 1f) {
            LinearProgressIndicator(
                progress = { page.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            )
        }
    }
}
