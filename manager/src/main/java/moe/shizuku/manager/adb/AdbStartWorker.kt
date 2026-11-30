package moe.shizuku.manager.adb

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.AppConstants
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.starter.Starter
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.StartupCoordinator
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

@RequiresApi(Build.VERSION_CODES.R)
class AdbStartWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        workerRunning = true
        try {
            StartupCoordinator.recordEvent("WORKER_START", "attempt=$runAttemptCount")
            if (Shizuku.pingBinder()) {
                StartupCoordinator.onStartSucceeded("ADB")
                return Result.success()
            }

            if (StartupCoordinator.isAutoRetryStopped()) {
                StartupCoordinator.recordLog("ADB_WORKER", "SKIP doWork: retryStoppedByUser=true")
                return Result.failure()
            }

            val cr = applicationContext.contentResolver

            // Give the system time to stabilize after reboot before toggling wireless debugging.
            // Check adb_wifi_enabled (not isAdbEnabled, which is always true on Android 17 / USB debugging).
            val wifiAdbCurrentlyOn = runCatching {
                Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1
            }.getOrDefault(false)
            if (runAttemptCount == 0 && !wifiAdbCurrentlyOn) {
                val baseDelay = if (EnvironmentUtils.isSamsung()) 3000L else 1500L
                StartupCoordinator.recordLog("ADB_WORKER", "Initial boot/reconnect delay ${baseDelay}ms (adb_wifi_enabled=0)")
                delay(baseDelay)
            }

            // Keep ADB authorization from expiring without ever modifying Settings.Global.ADB_ENABLED.
            if (EnvironmentUtils.canToggleAdb(applicationContext)) {
                EnvironmentUtils.putGlobalLongSafely(applicationContext, "adb_allowed_connection_time", 0L)
            }

            // Fast path 1: TCP mode / 5555 loopback — works completely offline without Wi-Fi.
            if (ShizukuSettings.getTcpMode()) {
                val desiredPort = ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555
                val probeTimeouts = if (runAttemptCount == 0) intArrayOf(600, 1000, 1500) else intArrayOf(600)
                var ep: Pair<String, Int>? = null
                for ((idx, timeoutMs) in probeTimeouts.withIndex()) {
                    if (idx > 0) delay(300)
                    ep = AdbPortProber.probeOpenEndpoint(
                        port = desiredPort,
                        timeoutMs = timeoutMs,
                        caller = "AdbStartWorker.tcpMode",
                        context = applicationContext,
                        isBackground = true
                    )
                    if (ep != null) break
                }
                if (ep != null) {
                    AdbStarter.startAdb(applicationContext, ep.first, ep.second)
                    if (!Starter.waitForBinder()) {
                        throw TimeoutException("等待 Shizuku 服务响应超时 (${ep.first}:${ep.second})")
                    }
                    StartupCoordinator.onStartSucceeded("ADB")
                    return Result.success()
                }
            }

            val tcpPort = EnvironmentUtils.getLiveAdbTcpPort()
            if (tcpPort > 0 && !ShizukuSettings.getTcpMode()) {
                AdbStarter.stopTcp(applicationContext, tcpPort)
            }

            val savedPort = ShizukuSettings.getLastPort()
            val isWifiOk = !EnvironmentUtils.isWifiRequired(applicationContext) || ShizukuSettings.isForceStartWadbEnabled()

            // Fast path 2: force_start_wadb offline 5555 loopback probe
            if (ShizukuSettings.isForceStartWadbEnabled() && tcpPort <= 0 && savedPort <= 0) {
                val probePort = ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555
                val ep = AdbPortProber.probeOpenEndpoint(
                    port = probePort,
                    timeoutMs = 400,
                    caller = "AdbStartWorker.forceWadb",
                    context = applicationContext,
                    isBackground = true
                )
                if (ep != null) {
                    AdbStarter.startAdb(applicationContext, ep.first, ep.second)
                    if (!Starter.waitForBinder()) {
                        throw TimeoutException("等待 Shizuku 服务响应超时 (${ep.first}:${ep.second})")
                    }
                    StartupCoordinator.onStartSucceeded("ADB")
                    return Result.success()
                }
            }

            // Fast path 3: known live tcpPort or (on first attempt) savedPort open on 127.0.0.1 loopback
            val tcpEndpoint = if (tcpPort > 0 && isWifiOk) {
                AdbPortProber.probeOpenEndpoint(
                    port = tcpPort,
                    timeoutMs = 400,
                    caller = "AdbStartWorker.tcpPort",
                    context = applicationContext,
                    isBackground = true
                )
            } else null

            val savedEndpoint = if (tcpEndpoint == null && savedPort > 0 && isWifiOk && runAttemptCount == 0) {
                AdbPortProber.probeOpenEndpoint(
                    port = savedPort,
                    timeoutMs = 400,
                    caller = "AdbStartWorker.savedPort",
                    context = applicationContext,
                    isBackground = true
                )
            } else null

            val directEndpoint = tcpEndpoint ?: savedEndpoint
            if (directEndpoint != null) {
                AdbStarter.startAdb(applicationContext, directEndpoint.first, directEndpoint.second)
                if (!Starter.waitForBinder()) {
                    throw TimeoutException("等待 Shizuku 服务响应超时 (${directEndpoint.first}:${directEndpoint.second})")
                }
                StartupCoordinator.onStartSucceeded("ADB")
                return Result.success()
            }

            // Upstream mDNS wireless discovery loop with Samsung One UI reset retries and guaranteed cleanup
            var wifiObserver: ContentObserver? = null
            var unlockReceiver: BroadcastReceiver? = null
            var adbMdnsRef: AdbMdns? = null
            var timeoutJob: Job? = null

            val (resolvedHost, port) = try {
                callbackFlow {
                    val adbMdns = AdbMdns(applicationContext, AdbMdns.TLS_CONNECT, Observer { (_, p) ->
                        if (p > 0) {
                            trySend("127.0.0.1" to p)
                        }
                    }, isBackground = true)
                    adbMdnsRef = adbMdns

                    var awaitingAuth = false
                    var samsungResetCount = 0
                    val maxSamsungResets = if (EnvironmentUtils.isSamsung()) 4 else 0

                    fun startDiscoveryWithTimeout() {
                        adbMdns.start()
                        timeoutJob?.cancel()
                        timeoutJob = launch {
                            delay(MDNS_DISCOVERY_TIMEOUT_MS)
                            val fallbackLoopbackPort = withContext(Dispatchers.IO) {
                                AdbPortProber.findActiveLoopbackPort(
                                    context = applicationContext,
                                    timeoutMs = 200,
                                    caller = "AdbStartWorker.mdnsTimeoutFallback",
                                    isBackground = true,
                                    forceRefresh = true
                                )
                            }
                            if (fallbackLoopbackPort in 1..65535) {
                                Log.i(AppConstants.TAG, "doWork: mDNS timed out, falling back to loopback port $fallbackLoopbackPort")
                                trySend("127.0.0.1" to fallbackLoopbackPort)
                            } else {
                                close(TimeoutException("Timed out during mDNS port discovery"))
                            }
                        }
                    }

                    fun handleAuth() {
                        val km = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        if (km?.isKeyguardLocked == true) {
                            runCatching {
                                val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
                                    nm.createNotificationChannel(
                                        NotificationChannel(
                                            CHANNEL_ID,
                                            applicationContext.getString(R.string.notification_channel_adb_pairing),
                                            NotificationManager.IMPORTANCE_LOW
                                        )
                                    )
                                }
                                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                                    .setSmallIcon(R.drawable.ic_system_icon)
                                    .setContentTitle(applicationContext.getString(R.string.app_name))
                                    .setContentText("等待解锁后自动启动无线调试服务…")
                                    .setOngoing(true)
                                    .setSilent(true)
                                    .build()
                                val foregroundInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    ForegroundInfo(
                                        NOTIFICATION_ID,
                                        notification,
                                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                                    )
                                } else {
                                    ForegroundInfo(NOTIFICATION_ID, notification)
                                }
                                launch {
                                    runCatching { setForeground(foregroundInfo) }
                                        .onFailure { Log.w(AppConstants.TAG, "doWork: foreground promotion failed", it) }
                                }
                            }
                            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
                            val receiver = object : BroadcastReceiver() {
                                override fun onReceive(context: Context, intent: Intent) {
                                    if (intent.action == Intent.ACTION_USER_PRESENT) {
                                        runCatching { context.unregisterReceiver(this) }
                                        unlockReceiver = null
                                        EnvironmentUtils.putGlobalIntSafely(applicationContext, "adb_wifi_enabled", 1)
                                    }
                                }
                            }
                            unlockReceiver = receiver
                            ContextCompat.registerReceiver(
                                applicationContext,
                                receiver,
                                filter,
                                ContextCompat.RECEIVER_NOT_EXPORTED
                            )
                        } else {
                            awaitingAuth = true
                        }
                        timeoutJob?.cancel()
                        adbMdns.stop()
                    }

                    val observer = object : ContentObserver(null) {
                        override fun onChange(selfChange: Boolean) {
                            when (runCatching { Settings.Global.getInt(cr, "adb_wifi_enabled", 0) }.getOrDefault(0)) {
                                0 -> if (awaitingAuth) {
                                    close(SecurityException("Network is not authorized for wireless debugging"))
                                } else if (samsungResetCount < maxSamsungResets) {
                                    samsungResetCount++
                                    launch {
                                        delay(300L * samsungResetCount)
                                        EnvironmentUtils.putGlobalIntSafely(applicationContext, "adb_wifi_enabled", 1)
                                    }
                                } else {
                                    handleAuth()
                                }
                                1 -> startDiscoveryWithTimeout()
                            }
                        }
                    }
                    wifiObserver = observer

                    cr.registerContentObserver(Settings.Global.getUriFor("adb_wifi_enabled"), false, observer)
                    EnvironmentUtils.putGlobalIntSafely(applicationContext, "adb_wifi_enabled", 1)
                    startDiscoveryWithTimeout()

                    awaitClose {
                        adbMdns.stop()
                        timeoutJob?.cancel()
                        wifiObserver?.let { obs ->
                            wifiObserver = null
                            runCatching { cr.unregisterContentObserver(obs) }
                        }
                        unlockReceiver?.let { rcv ->
                            unlockReceiver = null
                            runCatching { applicationContext.unregisterReceiver(rcv) }
                        }
                    }
                }.first()
            } finally {
                timeoutJob?.cancel()
                adbMdnsRef?.stop()
                wifiObserver?.let { obs ->
                    wifiObserver = null
                    runCatching { cr.unregisterContentObserver(obs) }
                }
                unlockReceiver?.let { rcv ->
                    unlockReceiver = null
                    runCatching { applicationContext.unregisterReceiver(rcv) }
                }
            }

            Log.i(AppConstants.TAG, "doWork: resolved endpoint $resolvedHost:$port, starting ADB client")
            StartupCoordinator.recordLog("ADB_WORKER", "Resolved endpoint=$resolvedHost:$port")
            AdbStarter.startAdb(applicationContext, resolvedHost, port)
            if (!Starter.waitForBinder()) {
                throw TimeoutException("等待 Shizuku 服务响应超时 ($resolvedHost:$port)")
            }
            StartupCoordinator.onStartSucceeded("ADB")
            runCatching {
                (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                    ?.cancel(NOTIFICATION_ID)
            }
            Log.i(AppConstants.TAG, "doWork: Shizuku service successfully started and binder ready on $resolvedHost:$port")

            return Result.success()
        } catch (e: CancellationException) {
            StartupCoordinator.releaseInFlightIfIdle()
            throw e
        } catch (e: Exception) {
            Log.w(AppConstants.TAG, "AdbStartWorker failed on runAttempt $runAttemptCount", e)
            if (ShizukuStateMachine.get() == ShizukuStateMachine.State.STARTING) {
                ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPED)
            }
            return if (ShizukuStateMachine.update() == ShizukuStateMachine.State.RUNNING) {
                StartupCoordinator.onStartSucceeded("ADB")
                Result.success()
            } else {
                StartupCoordinator.onStartFailed(
                    reason = StartupCoordinator.classifyThrowable(e),
                    detail = e.localizedMessage ?: e.javaClass.simpleName,
                    userInitiated = false,
                    caller = "AdbStartWorker.doWork"
                )
                Result.retry()
            }
        } finally {
            workerRunning = false
        }
    }

    companion object {
        const val WORK_NAME = "adb_start_worker"
        private const val CHANNEL_ID = "AdbStartWorker"
        private const val NOTIFICATION_ID = 1448
        private const val MDNS_DISCOVERY_TIMEOUT_MS = 15_000L

        @Volatile
        private var workerRunning: Boolean = false

        fun enqueue(context: Context, forceReplace: Boolean = false) {
            val appContext = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val um = appContext.getSystemService(android.os.UserManager::class.java)
                if (um != null && !um.isUserUnlocked) {
                    StartupCoordinator.recordEvent("WORKER_ENQUEUE_SKIP", "reason=user_locked")
                    return
                }
            }

            if (!forceReplace && StartupCoordinator.isAutoRetryStopped()) {
                StartupCoordinator.recordLog("ADB_WORKER", "SKIP enqueue: retryStoppedByUser=true")
                return
            }

            runCatching {
                val waitsForWifi = EnvironmentUtils.getLiveAdbTcpPort() <= 0 && !ShizukuSettings.isForceStartWadbEnabled()
                val cb = Constraints.Builder()
                if (waitsForWifi) {
                    cb.setRequiredNetworkType(NetworkType.CONNECTED)
                }
                val request = OneTimeWorkRequestBuilder<AdbStartWorker>()
                    .setConstraints(cb.build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                    .build()

                val wm = WorkManager.getInstance(appContext)
                val runningNow = workerRunning || if (Looper.myLooper() != Looper.getMainLooper()) {
                    runCatching {
                        wm.getWorkInfosForUniqueWork(WORK_NAME).get(500, TimeUnit.MILLISECONDS)
                            ?.any { it.state == WorkInfo.State.RUNNING } == true
                    }.getOrDefault(false)
                } else {
                    false
                }

                // Never interrupt an already-RUNNING worker (e.g. active 15s mDNS discovery / TLS handshake).
                val policy = if (AdbStarter.keyOfferInFlight || runningNow) {
                    ExistingWorkPolicy.KEEP
                } else {
                    ExistingWorkPolicy.REPLACE
                }
                wm.enqueueUniqueWork(WORK_NAME, policy, request)
                StartupCoordinator.recordEvent(
                    "WORKER_ENQUEUE",
                    "policy=$policy waitsForWifi=$waitsForWifi forceReplace=$forceReplace runningNow=$runningNow"
                )
            }.onFailure { err ->
                Log.w(AppConstants.TAG, "AdbStartWorker.enqueue failed", err)
                StartupCoordinator.recordEvent("WORKER_ENQUEUE_ERR", err.message ?: err.javaClass.simpleName)
            }
        }
    }
}
