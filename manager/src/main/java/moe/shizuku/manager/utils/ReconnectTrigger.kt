package moe.shizuku.manager.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import rikka.shizuku.Shizuku

/**
 * Re-attempts the startup connection when Wi-Fi / Ethernet comes back and Shizuku isn't running,
 * and restores `adb_wifi_enabled = 1` when Android resets it on a Wi-Fi drop (ported 1:1 from
 * upstream ShizukuPlus `ReconnectTrigger`).
 */
object ReconnectTrigger {

    private const val TAG = "ReconnectTrigger"
    private const val DEBOUNCE_MS = 15_000L
    private const val COLD_START_GRACE_MS = 5_000L
    private const val WIFI_KEY = "adb_wifi_enabled"

    @Volatile
    private var installedAt = 0L

    @Volatile
    private var graceRecheckPosted = false

    @Volatile
    private var lastAttemptAt = 0L

    @Volatile
    private var lastRepairAt = 0L

    @Volatile
    private var registered = false

    @Volatile
    private var lanNetwork: Network? = null

    @Synchronized
    fun install(context: Context) {
        if (registered) return
        val app = context.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(
                        network: Network,
                        caps: NetworkCapabilities
                    ) {
                        val lan =
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                        if (lan) lanNetwork = network
                        if (lan && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)) {
                            maybeReconnect(app)
                        }
                    }

                    override fun onLost(network: Network) {
                        if (network != lanNetwork) return
                        lanNetwork = null
                        StartupCoordinator.recordEvent("WIFI_LOST", "running=${ShizukuStateMachine.isRunning()}")
                    }
                }
            )
            registered = true
            installedAt = SystemClock.elapsedRealtime()
        }.onFailure { Log.w(TAG, "Could not register reconnect trigger", it) }
    }

    private fun maybeReconnect(context: Context) {
        val sinceInstall = SystemClock.elapsedRealtime() - installedAt
        if (sinceInstall < COLD_START_GRACE_MS) {
            if (!graceRecheckPosted) {
                graceRecheckPosted = true
                Handler(Looper.getMainLooper()).postDelayed(
                    { runCatching { maybeReconnect(context) } },
                    COLD_START_GRACE_MS - sinceInstall
                )
            }
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastAttemptAt < DEBOUNCE_MS) return

        restoreWirelessDebuggingIfDropped(context)

        val um = context.getSystemService(UserManager::class.java)
        val eligible = runCatching {
            val autoWanted = (ShizukuSettings.isKeepStartOnBoot() || ShizukuSettings.getWatchdog()) &&
                ShizukuSettings.isLastSettledStateRunning() &&
                !StartupCoordinator.isAutoRetryStopped()
            val modeSupported = when (ShizukuSettings.getLastLaunchMode()) {
                ShizukuSettings.LaunchMethod.ADB ->
                    EnvironmentUtils.canToggleAdb(context) ||
                        ShizukuSettings.getTcpMode() ||
                        ShizukuSettings.isForceStartWadbEnabled() ||
                        ShizukuSettings.getLastPort() > 0 ||
                        EnvironmentUtils.getAdbTcpPort() > 0
                ShizukuSettings.LaunchMethod.ROOT -> true
                else -> ShizukuSettings.isKeepStartOnBoot()
            }
            autoWanted &&
                modeSupported &&
                !ShizukuStateMachine.isRunning() &&
                !Shizuku.pingBinder() &&
                ShizukuStateMachine.get() != ShizukuStateMachine.State.STARTING &&
                (um == null || um.isUserUnlocked)
        }.getOrDefault(false)

        if (!eligible) return

        lastAttemptAt = now
        Log.i(TAG, "Wi-Fi available while Shizuku is not running - retrying start")
        StartupCoordinator.recordEvent("WIFI_RECONNECT", "triggering ShizukuReceiverStarter.start")
        runCatching { ShizukuReceiverStarter.start(context, forceStart = false) }
            .onFailure { Log.w(TAG, "Reconnect start failed", it) }
    }

    /**
     * Android resets `adb_wifi_enabled` to 0 when Wi-Fi drops. With a live ADB-mode server,
     * restore it on Wi-Fi reconnect so subsequent starts do not require manual toggling.
     * Never writes `Settings.Global.ADB_ENABLED`.
     */
    private fun restoreWirelessDebuggingIfDropped(context: Context) {
        if (!EnvironmentUtils.canToggleAdb(context)) return
        val wanted = runCatching {
            ShizukuStateMachine.isRunning() &&
                ShizukuSettings.isLastSettledStateRunning() &&
                ShizukuSettings.getLastLaunchMode() == ShizukuSettings.LaunchMethod.ADB &&
                !ShizukuSettings.getTcpMode() &&
                !ShizukuSettings.getAutoDisableUsbDebugging()
        }.getOrDefault(false)
        if (!wanted) return

        val current = runCatching {
            Settings.Global.getInt(context.contentResolver, WIFI_KEY, 0)
        }.getOrDefault(0)
        if (current == 1) return

        val now = System.currentTimeMillis()
        if (now - lastRepairAt < DEBOUNCE_MS) return
        lastRepairAt = now

        Thread {
            runCatching {
                if (EnvironmentUtils.putGlobalIntSafely(context, WIFI_KEY, 1)) {
                    Log.i(TAG, "Restored adb_wifi_enabled after Wi-Fi reconnect")
                }
            }.onFailure { Log.w(TAG, "adb_wifi_enabled restore failed", it) }
        }.start()
    }
}
