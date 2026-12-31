package mihon.feature.apikeyguide

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.openInBrowser
import kotlinx.coroutines.launch
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.SiteRoute
import mihon.domain.pornhwadb.interactor.SetApiKey
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Error
import mihon.icons.materialsymbols.rounded.Group
import mihon.icons.materialsymbols.rounded.Info
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.KeyboardArrowUp
import mihon.icons.materialsymbols.rounded.Star
import mihon.icons.materialsymbols.rounded.Sync
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

private const val DEVELOPER_PAGE_URL = "${SeriesDetails.WEBSITE_URL}/profile?tab=settings&section=developer"

private enum class GuideStep { Intro, Open, Create, Paste }

/** Shows how to get an API key from Pornhwa Database, and saves it. */
@Composable
fun ApiKeyGuideScreen() {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<ApiKeyGuideViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = GuideStep.entries[stepIndex]
    val apiKey = rememberTextFieldState()

    BackHandler(enabled = stepIndex > 0) { stepIndex-- }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.pornhwadb),
                navigateUp = { if (stepIndex > 0) stepIndex-- else navigator.pop() },
            )
        },
        bottomBar = {
            GuideActions(
                step = step,
                isSaved = state.isSaved,
                onNext = { stepIndex++ },
                onSave = { viewModel.save(apiKey.text.trim().toString()) },
                onClose = navigator::pop,
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxWidth(),
        ) {
            StepIndicator(stepIndex)
            // Every step starts at its top
            key(step) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .fillMaxWidth()
                        .padding(MaterialTheme.padding.medium),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyLarge) {
                        when (step) {
                            GuideStep.Intro -> IntroStep()
                            GuideStep.Open -> OpenStep(onOpen = { navigator.push(SiteRoute(DEVELOPER_PAGE_URL)) })
                            GuideStep.Create -> CreateStep()
                            GuideStep.Paste -> PasteStep(apiKey, state)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideActions(
    step: GuideStep,
    isSaved: Boolean,
    onNext: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val label = when (step) {
            GuideStep.Intro -> MR.strings.action_start
            GuideStep.Open -> MR.strings.onboarding_action_next
            GuideStep.Create -> MR.strings.api_key_guide_copied
            GuideStep.Paste -> if (isSaved) MR.strings.api_key_guide_done else MR.strings.action_save
        }
        Button(
            modifier = Modifier
                .widthIn(max = MAX_TEXT_WIDTH)
                .fillMaxWidth(),
            onClick = when {
                step != GuideStep.Paste -> onNext
                isSaved -> onClose
                else -> onSave
            },
        ) {
            Text(stringResource(label))
        }
        if (step == GuideStep.Intro) {
            TextButton(onClick = onClose) {
                Text(stringResource(MR.strings.action_not_now))
            }
        }
    }
}

@Composable
private fun StepIndicator(currentIndex: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.padding.medium),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        GuideStep.entries.indices.forEach { index ->
            val color = if (index <= currentIndex) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .background(color, CircleShape),
            ) {}
        }
    }
}

@Composable
private fun IntroStep() {
    StepText(
        title = stringResource(MR.strings.api_key_guide_title),
        description = stringResource(MR.strings.api_key_guide_intro),
    ) {
        IconLine(MaterialSymbols.Rounded.Group, stringResource(MR.strings.api_key_guide_characters))
        IconLine(MaterialSymbols.Rounded.Star, stringResource(MR.strings.api_key_guide_opinion))
        IconLine(MaterialSymbols.Rounded.Sync, stringResource(MR.strings.api_key_guide_progress))
        IconLine(MaterialSymbols.Rounded.Info, stringResource(MR.strings.api_key_guide_privacy))
    }
}

@Composable
private fun OpenStep(onOpen: () -> Unit) {
    val context = LocalContext.current
    var showPictures by rememberSaveable { mutableStateOf(false) }

    TextAndPictures(
        text = {
            StepText(
                title = stringResource(MR.strings.api_key_guide_open_title),
                description = stringResource(MR.strings.api_key_guide_open),
            ) {
                FilledTonalButton(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
                    Text(stringResource(MR.strings.api_key_guide_open_action))
                }
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { context.openInBrowser(DEVELOPER_PAGE_URL) },
                ) {
                    Text(stringResource(MR.strings.action_open_in_browser))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button) { showPictures = !showPictures }
                        .padding(MaterialTheme.padding.small),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(MR.strings.api_key_guide_find))
                    Icon(
                        imageVector = if (showPictures) {
                            MaterialSymbols.Rounded.KeyboardArrowUp
                        } else {
                            MaterialSymbols.Rounded.KeyboardArrowDown
                        },
                        contentDescription = null,
                    )
                }
            }
        },
        pictures = {
            if (showPictures) {
                Picture(R.drawable.api_key_guide_menu, 262.dp, stringResource(MR.strings.api_key_guide_find_menu))
                Picture(
                    R.drawable.api_key_guide_preferences,
                    436.dp,
                    stringResource(MR.strings.api_key_guide_find_preferences),
                )
                Picture(
                    R.drawable.api_key_guide_developer,
                    420.dp,
                    stringResource(MR.strings.api_key_guide_find_developer),
                )
            }
        },
    )
}

@Composable
private fun CreateStep() {
    TextAndPictures(
        text = {
            StepText(
                title = stringResource(MR.strings.api_key_guide_create_title),
                description = null,
            ) {
                Picture(R.drawable.api_key_guide_create, 420.dp, stringResource(MR.strings.api_key_guide_create))
            }
        },
        pictures = {
            Picture(
                R.drawable.api_key_guide_permissions,
                470.dp,
                stringResource(MR.strings.api_key_guide_permissions, stringResource(MR.strings.app_name)),
            )
            Text(
                text = stringResource(MR.strings.api_key_guide_copy),
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@Composable
private fun PasteStep(apiKey: TextFieldState, state: ApiKeyGuideViewModel.State) {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    StepText(
        title = stringResource(MR.strings.api_key_guide_paste_title),
        description = stringResource(MR.strings.api_key_guide_paste),
    ) {
        OutlinedSecureTextField(
            modifier = Modifier.fillMaxWidth(),
            state = apiKey,
            enabled = !state.isSaved,
            label = { Text(stringResource(MR.strings.pornhwadb_api_key)) },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        )
        FilledTonalButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSaved,
            onClick = {
                scope.launch {
                    val clip = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                    val text = clip?.getItemAt(0)?.coerceToText(context)?.trim()
                    if (!text.isNullOrEmpty()) apiKey.setTextAndPlaceCursorAtEnd(text.toString())
                }
            },
        ) {
            Text(stringResource(MR.strings.api_key_guide_paste_action))
        }
        Column(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            SaveResult(state)
        }
    }
}

@Composable
private fun SaveResult(state: ApiKeyGuideViewModel.State) {
    when (state) {
        ApiKeyGuideViewModel.State.Editing -> {}
        ApiKeyGuideViewModel.State.Empty -> {
            ErrorLine(stringResource(MR.strings.api_key_guide_empty))
        }
        ApiKeyGuideViewModel.State.Checking -> {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        is ApiKeyGuideViewModel.State.Checked -> when (state.result) {
            SetApiKey.Result.Connected -> {
                IconLine(MaterialSymbols.Rounded.Check, stringResource(MR.strings.api_key_guide_connected))
            }
            SetApiKey.Result.Rejected -> {
                ErrorLine(stringResource(MR.strings.api_key_guide_rejected))
            }
            SetApiKey.Result.Unchecked -> {
                IconLine(MaterialSymbols.Rounded.Info, stringResource(MR.strings.api_key_guide_unchecked))
            }
        }
    }
}

@Composable
private fun ErrorLine(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Error,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
        )
        Text(text = text, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun IconLine(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(text = text)
    }
}

@Composable
private fun StepText(
    title: String,
    description: String?,
    content: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .widthIn(max = MAX_TEXT_WIDTH)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        if (description != null) {
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
    }
}

/** Side by side where there is room for it. */
@Composable
private fun TextAndPictures(
    text: @Composable () -> Unit,
    pictures: @Composable () -> Unit,
) {
    if (isTabletUi()) {
        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.large)) {
            Column(modifier = Modifier.weight(1f)) { text() }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
            ) {
                pictures()
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)) {
            text()
            pictures()
        }
    }
}

@Composable
private fun Picture(@DrawableRes image: Int, width: Dp, caption: String) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        Text(text = caption)
        Image(
            painter = painterResource(image),
            // The caption says what to do with it
            contentDescription = null,
            modifier = Modifier
                .width(width)
                .clip(MaterialTheme.shapes.small)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            contentScale = ContentScale.FillWidth,
        )
    }
}

private val MAX_TEXT_WIDTH = 480.dp
