package moe.shizuku.manager.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.Log
import moe.shizuku.manager.AppConstants
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbStarter
import moe.shizuku.manager.maxhz.MaxHzPrefs
import moe.shizuku.manager.maxhz.MaxHzService
import moe.shizuku.manager.service.WatchdogAlarmReceiver
import moe.shizuku.manager.service.WatchdogService
import moe.shizuku.manager.service.WatchdogWorker
import moe.shizuku.manager.utils.AccessibilityHelper
import moe.shizuku.manager.utils.ReconnectTrigger
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.StartupCoordinator
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

class BootCompleteReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val handled = when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_PRESENT,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON" -> true
            else -> false
        }
        if (!handled) return

        Log.i(AppConstants.TAG, "BootCompleteReceiver triggered by: $action")
        StartupCoordinator.recordEvent(
            "BOOT_RECEIVER",
            "action=$action keepBoot=${ShizukuSettings.isKeepStartOnBoot()} watchdog=${ShizukuSettings.getWatchdog()} lastRunning=${ShizukuSettings.isLastSettledStateRunning()} mode=${ShizukuSettings.getLastLaunchMode()}"
        )

        if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            Log.d(AppConstants.TAG, "LOCKED_BOOT_COMPLETED — deferring start to BOOT_COMPLETED")
            return
        }

        if (action == Intent.ACTION_USER_PRESENT) {
            val um = context.getSystemService(UserManager::class.java)
            if (um != null && !um.isUserUnlocked) return

            startMaxHzServiceIfNeeded(context)
            runCatching { AccessibilityHelper.ensureAccessibilityAlive(context) }

            if (ShizukuSettings.getWatchdog()) {
                runCatching {
                    if (!WatchdogService.isRunning()) {
                        WatchdogService.start(context)
                    }
                    WatchdogAlarmReceiver.scheduleNext(context)
                }.onFailure { Log.w(AppConstants.TAG, "Watchdog start on USER_PRESENT skipped", it) }
            }

            ReconnectTrigger.onUserUnlocked(context)

            val shouldAutoStart = (ShizukuSettings.isKeepStartOnBoot() || ShizukuSettings.getWatchdog()) &&
                ShizukuSettings.isLastSettledStateRunning() &&
                !StartupCoordinator.isAutoRetryStopped()

            if (shouldAutoStart &&
                !ShizukuStateMachine.isRunning() &&
                ShizukuStateMachine.get() != ShizukuStateMachine.State.STARTING &&
                !runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            ) {
                Log.i(AppConstants.TAG, "User unlocked device while Shizuku is stopped — triggering revival")
                startBounded(context, forceStart = false)
            }
            return
        }

        val isRealBoot = action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"
        if (isRealBoot && ShizukuSettings.isKeepStartOnBoot()) {
            // A real boot honours the user's standing "start on boot" choice.
            ShizukuSettings.setLastSettledStateRunning(true)
            StartupCoordinator.resumeAutoRetry()
        }

        if (ShizukuSettings.getTcpMode()) {
            val tcpPort = ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555
            AdbStarter.enableAdbTcpAsync(tcpPort)
        }

        startMaxHzServiceIfNeeded(context)

        val shouldStartOnBoot = ShizukuSettings.isKeepStartOnBoot() ||
            (ShizukuSettings.getWatchdog() && ShizukuSettings.isLastSettledStateRunning())

        if (shouldStartOnBoot && !StartupCoordinator.isAutoRetryStopped()) {
            startBounded(context, forceStart = false)
        } else {
            Log.d(AppConstants.TAG, "Start on boot disabled or manually stopped; skipping boot start")
            StartupCoordinator.recordEvent(
                "BOOT_SKIP",
                "shouldStartOnBoot=$shouldStartOnBoot stoppedByUser=${StartupCoordinator.isAutoRetryStopped()}"
            )
        }

        try {
            if (ShizukuSettings.getWatchdog()) {
                if (Build.VERSION.SDK_INT >= 35) {
                    WatchdogWorker.enqueueExpeditedStart(context.applicationContext)
                    val um = context.getSystemService(UserManager::class.java)
                    if (um == null || um.isUserUnlocked) {
                        runCatching { WatchdogService.start(context) }
                    }
                } else {
                    WatchdogService.start(context)
                }
                WatchdogAlarmReceiver.scheduleNext(context)
            }
        } catch (e: Exception) {
            Log.w(AppConstants.TAG, "Watchdog start skipped", e)
        }

        try {
            AccessibilityHelper.ensureAccessibilityAlive(context)
        } catch (e: Exception) {
            Log.w(AppConstants.TAG, "Accessibility auto-restore skipped", e)
        }
    }

    private fun startBounded(context: Context, forceStart: Boolean) {
        val pendingResult = goAsync()
        val finished = AtomicBoolean(false)
        val finishOnce = {
            if (finished.compareAndSet(false, true)) {
                try {
                    pendingResult.finish()
                } catch (e: Exception) {
                    Log.w(AppConstants.TAG, "Error finishing pendingResult", e)
                }
            }
        }
        // Keep BroadcastReceiver within Android's ANR window even while Root retries su up to 8 times.
        Handler(Looper.getMainLooper()).postDelayed(finishOnce, RECEIVER_DEADLINE_MS)
        try {
            ShizukuReceiverStarter.start(context, forceStart = forceStart) {
                finishOnce()
            }
        } catch (e: Exception) {
            Log.w(AppConstants.TAG, "Auto-start skipped (service not ready, e.g. direct boot)", e)
            finishOnce()
        }
    }

    private fun startMaxHzServiceIfNeeded(context: Context) {
        if (MaxHzPrefs.requiresBackgroundService(context)) {
            val serviceIntent = Intent(context, MaxHzService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }.onFailure {
                Log.w(AppConstants.TAG, "Unable to start MaxHz service on boot", it)
            }
        }
    }

    companion object {
        private const val RECEIVER_DEADLINE_MS = 8_000L
    }
}
