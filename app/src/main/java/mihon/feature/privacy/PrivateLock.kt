package mihon.feature.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.isAuthenticationSupported
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaNotesRoute
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.MigrateSearchRoute
import mihon.core.navigation.MigrateSourceSearchRoute
import mihon.core.navigation.MigrationConfigRoute
import mihon.core.navigation.MigrationListRoute
import mihon.core.navigation.TrackInfoDialogRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Lock
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

/** Opens the private categories once the user has confirmed who they are, then runs the given action. */
@Composable
fun rememberPrivateUnlock(): (onUnlocked: () -> Unit) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) {
        { onUnlocked ->
            val _ = scope.launch {
                // Without a screen lock there is nothing to ask for, and authenticating would just succeed
                if (!context.isAuthenticationSupported()) {
                    context.toast(MR.strings.private_needs_screen_lock)
                    return@launch
                }
                val isConfirmed = (context as FragmentActivity).authenticate(
                    title = context.stringResource(MR.strings.unlock_private_title),
                    subtitle = null,
                )
                if (isConfirmed) {
                    context.appGraph.privateCategoriesLock.unlock()
                    onUnlocked()
                }
            }
        }
    }
}

@Composable
fun PrivateLockedContent(modifier: Modifier = Modifier) {
    val unlock = rememberPrivateUnlock()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Lock,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(MR.strings.private_locked),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = { unlock {} }) {
            Text(text = stringResource(MR.strings.action_unlock_private))
        }
    }
}

/** Shows [content] unless one of the entries is private and closed. */
@Composable
fun PrivateGate(mangaIds: List<Long>, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val hiddenIds by context.appGraph.privateEntries.hiddenIds.collectAsStateWithLifecycle()
    val hidden = hiddenIds ?: return
    if (mangaIds.none(hidden::contains)) {
        content()
        return
    }
    val navigator = LocalNavigator.current
    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.private_category),
                navigateUp = { val _ = navigator.pop() },
                scrollBehavior = it,
            )
        },
    ) { contentPadding ->
        PrivateLockedContent(modifier = Modifier.padding(contentPadding))
    }
}

/** The entries a screen is about. */
val NavKey.mangaIds: List<Long>
    get() = when (this) {
        is MangaRoute -> listOf(mangaId)
        is MangaNotesRoute -> listOf(mangaId)
        is TrackInfoDialogRoute -> listOf(mangaId)
        is MigrateSearchRoute -> listOf(mangaId)
        is MigrateSourceSearchRoute -> listOf(currentMangaId)
        is MigrationConfigRoute -> mangaIds
        is MigrationListRoute -> mangaIds
        else -> emptyList()
    }
