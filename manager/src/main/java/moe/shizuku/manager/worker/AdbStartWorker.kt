package moe.shizuku.manager.worker

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.work.*
import java.util.concurrent.TimeUnit
import moe.shizuku.manager.AppConstants
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.receiver.ShizukuReceiverStarter.WorkerState
import moe.shizuku.manager.ktx.ensureWorkManager
import moe.shizuku.manager.start.AdbStartRun
import moe.shizuku.manager.start.StartRetryRule
import moe.shizuku.manager.utils.Diag
import moe.shizuku.manager.utils.EnvironmentUtils

/**
 * Runs [AdbStartRun] as unique, retried work.
 *
 * All the starting is in [AdbStartRun]; what is left here is what only WorkManager provides: the
 * queue (one start at a time, the newest replacing the one before it), the Wi-Fi constraint, the
 * backoff between retries, and the foreground promotion the platform grants a worker.
 */
class AdbStartWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params), AdbStartRun.Host {

    /** The method this start was asked for, so notifications retry the same way. */
    private var requestedMethod = ShizukuSettings.StartMethod.WIRELESS
    private var forceNormal = false
    private var generation = 0L

    private fun readRequest() {
        requestedMethod = inputData.getInt(KEY_START_METHOD, ShizukuSettings.StartMethod.WIRELESS)
        generation = inputData.getLong(KEY_GENERATION, 0L)
        val previousAttempts = maxOf(runAttemptCount, ShizukuSettings.getForcedStartAttempts())
        forceNormal = inputData.getBoolean(KEY_FORCE_NORMAL, false) ||
            (ShizukuSettings.startsWithoutWifi(requestedMethod) && previousAttempts >= StartRetryRule.FORCED_ATTEMPTS)
        if (forceNormal) requestedMethod = ShizukuSettings.StartMethod.WIRELESS
    }

    override suspend fun doWork(): Result {
        readRequest()
        var outcome = attempt()
        if (outcome == AdbStartRun.Outcome.RETRY && shouldFallBack()) {
            Diag.info(AppConstants.TAG, "Start without Wi-Fi failed; falling back to normal Wireless debugging")
            forceNormal = true
            requestedMethod = ShizukuSettings.StartMethod.WIRELESS
            outcome = attempt()
        }
        if (isStopped || ShizukuSettings.getManuallyStopped()) return Result.failure()
        if (outcome == AdbStartRun.Outcome.RETRY) return Result.retry()
        ShizukuSettings.setForcedStartAttempts(0)
        if (outcome == AdbStartRun.Outcome.SUCCESS) return Result.success()
        cancelStartNotification()
        return Result.failure()
    }

    private suspend fun attempt(): AdbStartRun.Outcome {
        if (forceNormal) {
            if (isStopped || ShizukuSettings.getManuallyStopped()) return AdbStartRun.Outcome.FAILURE
            ShizukuSettings.setRunningStartMethod(requestedMethod)
        }
        return AdbStartRun(
            applicationContext,
            this,
            adbRoot = inputData.getBoolean(KEY_ADB_ROOT, false),
            forceNormal = forceNormal,
            generation = generation
        ).execute(requestedMethod)
    }

    private fun shouldFallBack(): Boolean {
        if (forceNormal || !ShizukuSettings.startsWithoutWifi(requestedMethod) ||
            isStopped || ShizukuSettings.getManuallyStopped()
        ) return false
        val attempts = StartRetryRule.attemptsMade(runAttemptCount, ShizukuSettings.getForcedStartAttempts())
        ShizukuSettings.setForcedStartAttempts(attempts)
        if (!StartRetryRule.shouldRetry(forced = true, attemptsMade = attempts)) return true
        Diag.info(
            AppConstants.TAG,
            "Forced wireless start failed (attempt $attempts of ${StartRetryRule.FORCED_ATTEMPTS}); retrying"
        )
        return false
    }

    private fun cancelStartNotification() {
        (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(ShizukuReceiverStarter.NOTIFICATION_ID)
    }

    override fun notify(state: WorkerState) =
        ShizukuReceiverStarter.updateNotification(applicationContext, state, requestedMethod, forceNormal)

    override suspend fun promoteToForeground() = setForeground(buildForegroundInfo())

    override fun promoteToForegroundAsync() {
        setForegroundAsync(buildForegroundInfo())
    }

    /** Required for expedited work on Android 11 and lower, where WorkManager runs it in a
     * foreground service. Without it setExpedited crashes before doWork gets a chance. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        readRequest()
        return buildForegroundInfo()
    }

    override fun stoppedState(): WorkerState =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            WorkerState.AWAITING_RETRY
        } else {
            when (stopReason) {
                WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> WorkerState.AWAITING_WIFI
                WorkInfo.STOP_REASON_CANCELLED_BY_APP -> WorkerState.STOPPED
                else -> WorkerState.AWAITING_RETRY
            }
        }

    /**
     * The type has to be handed over here, not only declared in the manifest: WorkManager passes
     * on what this carries, so the two argument form asks for a foreground service with no type at
     * all, which Android 14 refuses outright and takes the process down with it. That combination is
     * the locked-device start, and therefore every start a reboot makes, which is where the crashes
     * came from: the manifest was right and the call was not.
     */
    private fun buildForegroundInfo(): ForegroundInfo {
        val notification: Notification = ShizukuReceiverStarter.buildNotification(
            applicationContext,
            null,
            requestedMethod,
            forceNormal
        )
        return if (Build.VERSION.SDK_INT >= 34) {
            ForegroundInfo(
                ShizukuReceiverStarter.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            ForegroundInfo(ShizukuReceiverStarter.NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val KEY_START_METHOD = "start_method"
        const val KEY_ADB_ROOT = "adb_root"
        const val KEY_FORCE_NORMAL = "force_normal"
        const val KEY_GENERATION = "start_generation"

        /**
         * The unique name the queued start goes under. Named once because three places cancel it:
         * a stop, the notification's own Cancel, and a server that came up some other way.
         */
        const val UNIQUE_WORK_NAME = "adb_start_worker"

        /**
         * Queues one start, and says whether it was queued.
         *
         * False when this process has no WorkManager to queue it in, which is the case for a
         * process that started before the first unlock and never had one set up. The caller has
         * to say the start failed rather than let it look as if it is under way.
         */
        fun enqueue(
            context: Context,
            startMethod: Int = ShizukuSettings.StartMethod.WIRELESS,
            immediate: Boolean = false,
            adbRoot: Boolean = false,
            forceNormal: Boolean = false,
            generation: Long = 0L
        ): Boolean {
            val usbMethod = startMethod == ShizukuSettings.StartMethod.USB
            val cb = Constraints.Builder()
            val withoutNetwork = !forceNormal && ShizukuSettings.startsWithoutWifi(startMethod)
            val needsNetwork = !usbMethod && EnvironmentUtils.isWifiRequired(forceWireless = withoutNetwork)
            if (needsNetwork && !immediate && !EnvironmentUtils.isWifiConnected()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val networkRequest = NetworkRequest.Builder()
                        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                        .build()
                    cb.setRequiredNetworkRequest(networkRequest, NetworkType.UNMETERED)
                } else {
                    cb.setRequiredNetworkType(NetworkType.UNMETERED)
                }
            }
            val constraints = cb.build()

            if (!forceNormal) {
                ShizukuSettings.setForcedStartAttempts(0)
            }

            val inputData = workDataOf(
                KEY_START_METHOD to startMethod,
                KEY_ADB_ROOT to adbRoot,
                KEY_FORCE_NORMAL to forceNormal,
                KEY_GENERATION to generation
            )

            val requestBuilder = OneTimeWorkRequestBuilder<AdbStartWorker>()
                .setConstraints(constraints)
                .setInputData(inputData)
                // Retry about once a minute, doubling as it keeps failing: a boot start
                // usually just needs to wait for Wi-Fi to associate, and giving up after
                // one attempt is what left Shizuku down until the next manual start.
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)

            // An immediate start is one somebody asked for, including the authenticated START
            // broadcast. Ordinary work queued from the background can sit until the app is next
            // opened, which is the difference between an intent that starts Shizuku and the same
            // start from the screen. Expedite it; if the quota is gone, it still runs as normal.
            if (immediate) {
                requestBuilder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }

            val request = requestBuilder.build()

            // A process that started before the first unlock has no WorkManager, and asking it
            // for one throws. A start that cannot be queued has failed, and says so here rather
            // than letting the exception out of a call the caller cannot catch it from.
            if (!context.ensureWorkManager()) {
                Diag.warn("AdbStartWorker", "No WorkManager to queue a start with")
                return false
            }
            return runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
                true
            }.getOrElse {
                Diag.error("AdbStartWorker", "Could not queue the start", it)
                false
            }
        }
        const val CHANNEL_ID = AdbStartRun.CHANNEL_ID
        const val NOTIFICATION_ID = AdbStartRun.NOTIFICATION_ID
    }
}
