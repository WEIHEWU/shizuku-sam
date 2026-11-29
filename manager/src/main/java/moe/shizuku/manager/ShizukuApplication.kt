package moe.shizuku.manager

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.Configuration
import com.topjohnwu.superuser.Shell
import moe.shizuku.manager.ktx.logd
import moe.shizuku.manager.receiver.BootCompleteReceiver
import moe.shizuku.manager.service.WatchdogAlarmReceiver
import moe.shizuku.manager.service.WatchdogService
import moe.shizuku.manager.service.WatchdogWorker
import moe.shizuku.manager.utils.ReconnectTrigger
import moe.shizuku.manager.utils.ShizukuStateMachine
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.core.util.BuildUtils.atLeast30
import rikka.material.app.LocaleDelegate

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
        }

        // Register Wi-Fi / Ethernet reconnect trigger (upstream ShizukuPlus ReconnectTrigger)
        ReconnectTrigger.install(this)
    }

}
