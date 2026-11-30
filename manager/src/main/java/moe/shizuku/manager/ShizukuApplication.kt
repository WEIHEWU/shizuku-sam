package moe.shizuku.manager

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.work.Configuration
import com.topjohnwu.superuser.Shell
import moe.shizuku.manager.ktx.logd
import moe.shizuku.manager.receiver.BootCompleteReceiver
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.service.WatchdogAlarmReceiver
import moe.shizuku.manager.service.WatchdogService
import moe.shizuku.manager.service.WatchdogWorker
import moe.shizuku.manager.utils.ReconnectTrigger
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.StartupCoordinator
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.core.util.BuildUtils.atLeast30
import rikka.material.app.LocaleDelegate
import rikka.shizuku.Shizuku

lateinit var application: ShizukuApplication

class ShizukuApplication : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.INFO)
            .build()

    companion object {

        init {
            logd("ShizukuApplication", "init")

            @Suppress("DEPRECATION")
            Shell.setDefaultBuilder(Shell.Builder.create().setFlags(Shell.FLAG_REDIRECT_STDERR).setTimeout(20))
            if (Build.VERSION.SDK_INT >= 28) {
                HiddenApiBypass.setHiddenApiExemptions("")
            }
            if (atLeast30) {
                System.loadLibrary("adb")
            }
        }
    }

    private fun init(context: Context?) {
        ShizukuSettings.initialize(context)
        LocaleDelegate.defaultLocale = ShizukuSettings.getLocale()
        AppCompatDelegate.setDefaultNightMode(ShizukuSettings.getNightMode())
        ShizukuStateMachine.update()
    }

    override fun onCreate() {
        super.onCreate()
        application = this
        init(this)
        val userManager = getSystemService(Context.USER_SERVICE) as? UserManager
        val isUnlocked = userManager == null || userManager.isUserUnlocked

        // Auto-heal BootCompleteReceiver if an older version disabled it via PackageManager
        runCatching {
            val bootComp = ComponentName(this, BootCompleteReceiver::class.java)
            if (packageManager.getComponentEnabledSetting(bootComp) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                packageManager.setComponentEnabledSetting(
                    bootComp,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }

        if (isUnlocked) {
            if (ShizukuSettings.getWatchdog()) {
                WatchdogService.start(this)
                runCatching { WatchdogWorker.enqueue(this) }
                WatchdogAlarmReceiver.scheduleNext(this)
            }
            runCatching { WatchdogService.syncWithCurrentState(this) }
        } else {
            logd("ShizukuApplication", "User is locked (Direct Boot) - deferring Watchdog and auto-start until unlock")
            StartupCoordinator.recordEvent("APP_DIRECT_BOOT", "isUnlocked=false deferring Watchdog/auto-start")
        }

        registerUnlockWakeReceiver()

        // Register Wi-Fi / Ethernet reconnect trigger (upstream ShizukuPlus ReconnectTrigger)
        ReconnectTrigger.install(this)
    }

    private fun registerUnlockWakeReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                addAction(Intent.ACTION_USER_UNLOCKED)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val action = intent.action ?: return
                onUserUnlockedOrPresent(action)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }.onFailure {
            logd("ShizukuApplication", "Failed to register unlock wake receiver: ${it.message}")
        }
    }

    private fun onUserUnlockedOrPresent(trigger: String) {
        val userManager = getSystemService(Context.USER_SERVICE) as? UserManager
        if (userManager != null && !userManager.isUserUnlocked) {
            return
        }
        StartupCoordinator.recordEvent("UNLOCK_WAKE", "trigger=$trigger")

        if (ShizukuSettings.getWatchdog()) {
            runCatching {
                if (!WatchdogService.isRunning()) {
                    WatchdogService.start(this)
                }
                WatchdogWorker.enqueue(this)
                WatchdogAlarmReceiver.scheduleNext(this)
            }
        }
        runCatching { WatchdogService.syncWithCurrentState(this) }

        ReconnectTrigger.onUserUnlocked(this)

        val shouldAutoStart = (ShizukuSettings.isKeepStartOnBoot() || ShizukuSettings.getWatchdog()) &&
            ShizukuSettings.isLastSettledStateRunning() &&
            !StartupCoordinator.isAutoRetryStopped() &&
            !ShizukuStateMachine.isRunning() &&
            !runCatching { Shizuku.pingBinder() }.getOrDefault(false)

        if (shouldAutoStart) {
            runCatching {
                ShizukuReceiverStarter.start(this, forceStart = false)
            }
        }
    }

}
