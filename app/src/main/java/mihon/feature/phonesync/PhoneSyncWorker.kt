package mihon.feature.phonesync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.isConnectedToWifi
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.workManager
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import mihon.domain.phonesync.interactor.RunPhoneSync
import mihon.domain.phonesync.model.OtherVersion
import mihon.domain.phonesync.model.PhoneSyncResult
import mihon.domain.phonesync.service.PhoneSyncPreferences
import mihon.domain.phonesync.service.isPaired
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.text.DateFormat
import java.util.Date
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration
import mihon.icons.materialsymbols.R as MaterialSymbolsR

/** A sync round with the paired PC. Unrelated to [mihon.feature.librarysync.LibrarySyncWorker]. */
class PhoneSyncWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var runPhoneSync: RunPhoneSync

    @Inject private lateinit var preferences: PhoneSyncPreferences

    override suspend fun doWork(): Result {
        graph.inject(this)
        val result = runPhoneSync.await(
            // Files can be large, so they only go on Wi-Fi
            transferImages = context.isConnectedToWifi(),
            otherVersionLabel = ::getOtherVersionLabel,
        ) ?: return Result.success()

        when (result.error) {
            PhoneSyncResult.Error.NotReachable -> onNotReachable()
            PhoneSyncResult.Error.Unpaired -> {
                stop(context)
                showResult(context.stringResource(MR.strings.phone_sync_unpaired_by_pc))
            }
            else -> {}
        }
        return Result.success()
    }

    private fun onNotReachable() {
        val attempt = inputData.getInt(KEY_ATTEMPT, NO_ATTEMPT)
        val nextAttempt = attempt + 1
        RETRY_DELAYS.getOrNull(nextAttempt)?.let { delay ->
            val request = OneTimeWorkRequestBuilder<PhoneSyncWorker>()
                .setConstraints(CONNECTED)
                .setInitialDelay(delay.toJavaDuration())
                .setInputData(workDataOf(KEY_ATTEMPT to nextAttempt))
                .build()
            context.workManager.enqueueUniqueWork(RETRY_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        // Only by the usual rounds, so the user hears of it at most every few hours
        val lastSuccessAt = preferences.lastSuccessAt.get()
        val unreachableFor = Clock.System.now().toEpochMilliseconds() - lastSuccessAt
        if (attempt == NO_ATTEMPT && lastSuccessAt > 0 && unreachableFor > UNREACHABLE_NOTICE.inWholeMilliseconds) {
            showResult(context.stringResource(MR.strings.phone_sync_week_unreachable, preferences.pcName.get()))
        }
    }

    private fun getOtherVersionLabel(version: OtherVersion): String {
        val side = context.stringResource(
            if (version.isPhone) MR.strings.phone_sync_phone else MR.strings.phone_sync_pc,
        )
        val time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(version.changedAt))
        return context.stringResource(MR.strings.phone_sync_other_version, side, time)
    }

    private fun showResult(text: String) {
        context.notify(Notifications.ID_PHONE_SYNC_RESULT, Notifications.CHANNEL_COMMON) {
            setSmallIcon(MaterialSymbolsR.drawable.rounded_refresh)
            setContentTitle(context.stringResource(MR.strings.phone_sync))
            setContentText(text)
            setAutoCancel(true)
        }
    }

    companion object {
        private const val WORK_NAME = "PhoneSync"
        private const val NOW_WORK_NAME = "PhoneSyncNow"
        private const val AFTER_CHAPTER_WORK_NAME = "PhoneSyncAfterChapter"
        private const val RETRY_WORK_NAME = "PhoneSyncRetry"
        private const val KEY_ATTEMPT = "attempt"
        private const val NO_ATTEMPT = -1

        private val INTERVAL = 6.hours
        private val AFTER_CHAPTER_DELAY = 1.minutes
        private val RETRY_DELAYS = listOf(1.minutes, 5.minutes, 15.minutes, 60.minutes)
        private val UNREACHABLE_NOTICE = 7.days
        private val CONNECTED = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** The rounds every few hours, which WorkManager keeps until [stop]. */
        fun setupTask(context: Context) {
            val request = PeriodicWorkRequestBuilder<PhoneSyncWorker>(INTERVAL.toJavaDuration())
                .setConstraints(CONNECTED)
                .build()
            context.workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun startNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<PhoneSyncWorker>().setConstraints(CONNECTED).build()
            context.workManager.enqueueUniqueWork(NOW_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        /** A minute after a chapter is finished, so reading on to the next one sends both at once. */
        fun startAfterChapter(context: Context) {
            if (!context.appGraph.phoneSyncPreferences.isPaired) return
            val request = OneTimeWorkRequestBuilder<PhoneSyncWorker>()
                .setConstraints(CONNECTED)
                .setInitialDelay(AFTER_CHAPTER_DELAY.toJavaDuration())
                .build()
            context.workManager.enqueueUniqueWork(AFTER_CHAPTER_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun stop(context: Context) {
            listOf(WORK_NAME, NOW_WORK_NAME, AFTER_CHAPTER_WORK_NAME, RETRY_WORK_NAME).forEach {
                context.workManager.cancelUniqueWork(it)
            }
        }

        /** The round that the user started. */
        fun getStartedRound(context: Context) = context.workManager.getWorkInfosForUniqueWorkFlow(NOW_WORK_NAME)
    }
}
