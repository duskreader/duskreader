package mihon.feature.librarysync

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import dev.zacsweers.metro.Inject
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.util.Date
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import mihon.icons.materialsymbols.R as MaterialSymbolsR

class LibrarySyncWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var librarySync: LibrarySync

    override suspend fun doWork(): Result {
        graph.inject(this)
        context.cancelNotification(Notifications.ID_LIBRARY_SYNC_RESULT)

        val state = librarySync.state.value
        if (state !is LibrarySync.State.Finding && state !is LibrarySync.State.Uploading) {
            // The app was closed in the meantime, and what the user chose with it
            showResult(context.stringResource(MR.strings.library_sync_stopped))
            return Result.success()
        }

        setForegroundSafely()
        coroutineScope {
            val notificationJob = launch {
                librarySync.state.collect {
                    context.notify(Notifications.ID_LIBRARY_SYNC_PROGRESS, getProgressNotification(it))
                    delay(1.seconds)
                }
            }
            librarySync.run()
            notificationJob.cancel()
        }

        when (val result = librarySync.state.value) {
            is LibrarySync.State.Review -> showResult(context.stringResource(MR.strings.library_sync_found))
            is LibrarySync.State.Done -> {
                showResult(
                    context.stringResource(MR.strings.library_sync_done, result.uploadedCount, result.failedCount),
                )
            }
            is LibrarySync.State.Failed -> showResult(with(context) { result.error.formattedMessage })
            else -> {}
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_LIBRARY_SYNC_PROGRESS,
            getProgressNotification(librarySync.state.value),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    private fun getProgressNotification(state: LibrarySync.State) =
        context.notificationBuilder(Notifications.CHANNEL_LIBRARY_PROGRESS) {
            setSmallIcon(MaterialSymbolsR.drawable.rounded_refresh)
            setContentTitle(context.stringResource(MR.strings.library_sync))
            setContentIntent(NotificationHandler.openLibrarySyncPendingActivity(context))
            setOngoing(true)
            setOnlyAlertOnce(true)
            addAction(
                MaterialSymbolsR.drawable.rounded_close,
                context.stringResource(MR.strings.action_cancel),
                NotificationReceiver.cancelLibrarySyncPendingBroadcast(context),
            )
            when (state) {
                is LibrarySync.State.Finding -> {
                    setContentTitle(
                        context.stringResource(MR.strings.library_sync_finding, state.current, state.total),
                    )
                    setProgress(state.total, state.current, state.total == 0)
                }
                is LibrarySync.State.Uploading -> {
                    setContentTitle(
                        context.stringResource(MR.strings.library_sync_uploading, state.current, state.uploads.size),
                    )
                    setProgress(state.uploads.size, state.current, false)
                    if (state.pausedUntil != null) {
                        setContentText(
                            context.stringResource(
                                MR.strings.library_sync_paused,
                                state.pausedUntil.toTimeString(context),
                            ),
                        )
                    }
                }
                else -> {}
            }
        }.build()

    private fun showResult(text: String) {
        context.notify(Notifications.ID_LIBRARY_SYNC_RESULT, Notifications.CHANNEL_COMMON) {
            setSmallIcon(MaterialSymbolsR.drawable.rounded_check)
            setContentTitle(context.stringResource(MR.strings.library_sync))
            setContentText(text)
            setStyle(NotificationCompat.BigTextStyle().bigText(text))
            setContentIntent(NotificationHandler.openLibrarySyncPendingActivity(context))
            setAutoCancel(true)
        }
    }

    companion object {
        private const val WORK_NAME = "LibrarySync"

        fun start(context: Context) {
            // Without a connection it waits, and goes on where it stopped once there is one
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = OneTimeWorkRequestBuilder<LibrarySyncWorker>().setConstraints(constraints).build()
            // The worker that found the matches can still be finishing when the upload starts
            context.workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        suspend fun stop(context: Context) {
            context.appGraph.librarySync.cancel()
            context.workManager.cancelUniqueWork(WORK_NAME)
        }
    }
}

internal fun Instant.toTimeString(context: Context): String {
    return DateFormat.getTimeFormat(context).format(Date(toEpochMilliseconds()))
}
