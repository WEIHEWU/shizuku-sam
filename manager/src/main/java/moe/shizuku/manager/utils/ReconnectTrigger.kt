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
    private const val DEBOUNCE_MS = 8_000L
    private const val COLD_START_GRACE_MS = 2_000L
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

    @Volatile
    private var lanReady = false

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
                            lanReady = true
                            maybeReconnect(app, force = false, reason = "network_callback")
                        }
                    }

                    override fun onLost(network: Network) {
                        if (network != lanNetwork) return
                        lanNetwork = null
                        lanReady = false
                        StartupCoordinator.recordEvent("WIFI_LOST", "running=${ShizukuStateMachine.isRunning()}")
                    }
                }
            )
            registered = true
            installedAt = SystemClock.elapsedRealtime()
        }.onFailure { Log.w(TAG, "Could not register reconnect trigger", it) }
    }

    fun onUserUnlocked(context: Context) {
        maybeReconnect(context.applicationContext, force = true, reason = "user_unlocked")
    }

    private fun maybeReconnect(
        context: Context,
        force: Boolean = false,
        reason: String = "network_callback"
    ) {
        val um = context.getSystemService(UserManager::class.java)
        if (um != null && !um.isUserUnlocked) {
            StartupCoordinator.recordEvent("RECONNECT_DEFER", "reason=user_locked trigger=$reason lanReady=$lanReady")
            return
        }

        if (!force) {
            val sinceInstall = SystemClock.elapsedRealtime() - installedAt
            if (sinceInstall < COLD_START_GRACE_MS) {
                if (!graceRecheckPosted) {
                    graceRecheckPosted = true
                    Handler(Looper.getMainLooper()).postDelayed(
                        {
                            graceRecheckPosted = false
                            runCatching { maybeReconnect(context, force = false, reason = "grace_recheck") }
                        },
                        COLD_START_GRACE_MS - sinceInstall
                    )
                }
                return
            }
        }

        val now = System.currentTimeMillis()
        if (!force && now - lastAttemptAt < DEBOUNCE_MS) return

        restoreWirelessDebuggingIfDropped(context)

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
                ShizukuStateMachine.get() != ShizukuStateMachine.State.STARTING
        }.getOrDefault(false)

        if (!eligible) {
            StartupCoordinator.recordEvent(
                "RECONNECT_CHECK",
                "eligible=false trigger=$reason lanReady=$lanReady keepBoot=${ShizukuSettings.isKeepStartOnBoot()} watchdog=${ShizukuSettings.getWatchdog()} lastRunning=${ShizukuSettings.isLastSettledStateRunning()} stoppedByUser=${StartupCoordinator.isAutoRetryStopped()} state=${ShizukuStateMachine.get()}"
            )
            return
        }

        lastAttemptAt = now
        Log.i(TAG, "Wi-Fi/unlock available while Shizuku is not running - retrying start ($reason)")
        StartupCoordinator.recordEvent("WIFI_RECONNECT", "trigger=$reason lanReady=$lanReady -> ShizukuReceiverStarter.start")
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
