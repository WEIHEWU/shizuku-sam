package moe.shizuku.manager.home

import android.content.Context
import android.content.Intent
import android.os.Build
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbPairingTutorialActivity

/**
 * Starts the wireless ADB pairing flow directly without any pairing accessibility service.
 * When legacy pairing is enabled on Android 11+, opens the in-app pairing code dialog;
 * otherwise launches the standard notification pairing tutorial.
 */
fun Context.showAccessibilityDialog() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    if (ShizukuSettings.getLegacyPairing()) {
        runCatching {
            startActivity(AdbPairingTutorialActivity.inAppPairingIntent(this))
        }
        return
    }
    runCatching {
        startActivity(Intent(this, AdbPairingTutorialActivity::class.java))
    }
}
