package moe.shizuku.manager

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import moe.shizuku.manager.adb.AdbPairingService
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.service.WatchdogService
import moe.shizuku.manager.ui.ShizukuApp
import moe.shizuku.manager.utils.AppIconCache
import moe.shizuku.manager.utils.AppLocale

class MainActivity : FragmentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) return

        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onStart() {
        super.onStart()
        if (ShizukuSettings.getWatchdog() && !ShizukuSettings.getManuallyStopped()) {
            WatchdogService.onExternalSelfHealTrigger(
                applicationContext,
                reason = "main-activity-start",
                resetBreakerOnTrigger = true
            )
        }
    }

    override fun onResume() {
        super.onResume()
        AppLocale.reconcile(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            AppIconCache.onUiStopped()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        requestNotificationPermission()

        setContent {
            ShizukuApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.getBooleanExtra(AppConstants.EXTRA_START_SERVICE_VIA_WADB, false)) {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .cancel(AdbPairingService.NOTIFICATION_ID)
            ShizukuReceiverStarter.start(this, forceStart = true, userInitiated = true, reason = "wadb-intent")
        }
    }
}
