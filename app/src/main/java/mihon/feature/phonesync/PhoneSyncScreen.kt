package mihon.feature.phonesync

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.relativeTimeSpanString
import mihon.core.navigation.LocalNavigator
import mihon.domain.phonesync.model.PhoneSyncResult
import mihon.domain.phonesync.model.displayedFingerprint
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha

@Composable
fun PhoneSyncScreen() {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<PhoneSyncViewModel>()
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pairing by viewModel.pairing.collectAsStateWithLifecycle()
    val rounds by remember(context) { PhoneSyncWorker.getStartedRound(context) }
        .collectAsStateWithLifecycle(emptyList())
    val isSyncing = rounds.any { it.state == WorkInfo.State.RUNNING }
    var showUnpair by remember { mutableStateOf(false) }
    val scanPrompt = stringResource(MR.strings.phone_sync_scan_prompt)
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val text = result.contents
        when {
            text != null -> viewModel.onScanned(context, text)
            result.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true ->
                viewModel.onCameraRefused()
        }
    }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.phone_sync),
                navigateUp = navigator::pop,
                scrollBehavior = it,
            )
        },
    ) { contentPadding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
        val pcName = state.pcName
        if (pcName == null) {
            NotPaired(
                onScan = {
                    scanner.launch(
                        ScanOptions()
                            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            .setPrompt(scanPrompt)
                            .setBeepEnabled(false)
                            .setOrientationLocked(false),
                    )
                },
                onTypedIn = viewModel::onTypedIn,
                modifier = modifier,
            )
        } else {
            Paired(
                pcName = pcName,
                state = state,
                isSyncing = isSyncing,
                onSyncNow = { viewModel.syncNow(context) },
                onUnpair = { showUnpair = true },
                modifier = modifier,
            )
        }
    }

    when (val current = pairing) {
        null -> {}
        PhoneSyncViewModel.Pairing.Working -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(text = stringResource(MR.strings.phone_sync_pairing)) },
            text = { CircularProgressIndicator() },
        )
        is PhoneSyncViewModel.Pairing.Compare -> AlertDialog(
            onDismissRequest = viewModel::dismissPairing,
            confirmButton = {
                TextButton(onClick = { viewModel.confirmFingerprint(context, current) }) {
                    Text(text = stringResource(MR.strings.phone_sync_pair))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPairing) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
            title = { Text(text = stringResource(MR.strings.phone_sync_compare_title)) },
            text = {
                Text(
                    text = stringResource(MR.strings.phone_sync_compare, current.fingerprint.displayedFingerprint()),
                    fontFamily = FontFamily.Monospace,
                )
            },
        )
        is PhoneSyncViewModel.Pairing.Failed -> AlertDialog(
            onDismissRequest = viewModel::dismissPairing,
            confirmButton = {
                TextButton(onClick = viewModel::dismissPairing) {
                    Text(text = stringResource(MR.strings.action_ok))
                }
            },
            text = { Text(text = stringResource(current.message)) },
        )
    }

    if (showUnpair) {
        AlertDialog(
            onDismissRequest = { showUnpair = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnpair = false
                        viewModel.unpair(context)
                    },
                ) {
                    Text(text = stringResource(MR.strings.phone_sync_unpair))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnpair = false }) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
            text = { Text(text = stringResource(MR.strings.phone_sync_unpair_confirm, state.pcName.orEmpty())) },
        )
    }
}

@Composable
private fun NotPaired(
    onScan: () -> Unit,
    onTypedIn: (address: String, code: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var address by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(text = stringResource(MR.strings.phone_sync_intro))
        Button(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(MR.strings.phone_sync_scan))
        }
        Text(
            text = stringResource(MR.strings.phone_sync_type),
            style = MaterialTheme.typography.titleSmall,
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(text = stringResource(MR.strings.phone_sync_address)) },
            placeholder = { Text(text = stringResource(MR.strings.phone_sync_address_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text(text = stringResource(MR.strings.phone_sync_code)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onTypedIn(address, code) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onTypedIn(address, code) },
            enabled = address.isNotBlank() && code.isNotBlank(),
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(text = stringResource(MR.strings.phone_sync_pair))
        }
    }
}

@Composable
private fun Paired(
    pcName: String,
    state: PhoneSyncViewModel.State,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onUnpair: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(MR.strings.phone_sync_paired_with, pcName),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(MR.strings.phone_sync_schedule),
            modifier = Modifier.secondaryItemAlpha(),
        )
        LastResult(result = state.lastResult, lastSuccessAt = state.lastSuccessAt)
        Button(
            onClick = onSyncNow,
            enabled = !isSyncing,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(
                    if (isSyncing) MR.strings.phone_sync_syncing else MR.strings.phone_sync_now,
                ),
            )
        }
        TextButton(onClick = onUnpair, modifier = Modifier.align(Alignment.End)) {
            Text(text = stringResource(MR.strings.phone_sync_unpair))
        }
    }
}

@Composable
private fun LastResult(result: PhoneSyncResult?, lastSuccessAt: Long) {
    if (lastSuccessAt > 0) {
        Text(text = stringResource(MR.strings.phone_sync_last, relativeTimeSpanString(lastSuccessAt)))
    } else {
        Text(text = stringResource(MR.strings.phone_sync_never))
    }
    if (result == null) return
    val lines = when (result.error) {
        null -> listOfNotNull(
            stringResource(MR.strings.phone_sync_changes, result.received, result.sent),
            stringResource(MR.strings.phone_sync_images, result.imagesReceived, result.imagesSent)
                .takeIf { result.imagesReceived + result.imagesSent > 0 },
            stringResource(MR.strings.phone_sync_images_waiting, result.imagesWaiting).takeIf {
                result.imagesWaiting > 0
            },
            stringResource(MR.strings.phone_sync_images_rejected, result.imagesRejected)
                .takeIf { result.imagesRejected > 0 },
            stringResource(MR.strings.phone_sync_progress_waiting, result.progressWaiting)
                .takeIf { result.progressWaiting > 0 },
        )
        PhoneSyncResult.Error.NotReachable -> listOf(stringResource(MR.strings.phone_sync_not_reachable))
        PhoneSyncResult.Error.Unpaired -> listOf(stringResource(MR.strings.phone_sync_unpaired_by_pc))
        PhoneSyncResult.Error.WrongCertificate -> listOf(stringResource(MR.strings.phone_sync_wrong_certificate))
        PhoneSyncResult.Error.Failed -> listOf(stringResource(MR.strings.phone_sync_failed))
    }
    lines.forEach {
        Text(text = it, modifier = Modifier.secondaryItemAlpha())
    }
}
