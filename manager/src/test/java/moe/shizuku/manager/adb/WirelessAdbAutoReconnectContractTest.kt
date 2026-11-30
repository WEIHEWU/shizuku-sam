package moe.shizuku.manager.adb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WirelessAdbAutoReconnectContractTest {

    private val workerSource by lazy { managerFile("src/main/java/moe/shizuku/manager/adb/AdbStartWorker.kt").readText() }
    private val starterSource by lazy { managerFile("src/main/java/moe/shizuku/manager/adb/AdbStarter.kt").readText() }
    private val homeActivitySource by lazy { managerFile("src/main/java/moe/shizuku/manager/home/HomeActivity.kt").readText() }
    private val stateMachineSource by lazy { managerFile("src/main/java/moe/shizuku/manager/utils/ShizukuStateMachine.kt").readText() }
    private val envUtilsSource by lazy { managerFile("src/main/java/moe/shizuku/manager/utils/EnvironmentUtils.kt").readText() }
    private val reconnectSource by lazy { managerFile("src/main/java/moe/shizuku/manager/utils/ReconnectTrigger.kt").readText() }
    private val appSource by lazy { managerFile("src/main/java/moe/shizuku/manager/ShizukuApplication.kt").readText() }
    private val bootReceiverSource by lazy { managerFile("src/main/java/moe/shizuku/manager/receiver/BootCompleteReceiver.kt").readText() }
    private val receiverStarterSource by lazy { managerFile("src/main/java/moe/shizuku/manager/receiver/ShizukuReceiverStarter.kt").readText() }
    private val watchdogSource by lazy { managerFile("src/main/java/moe/shizuku/manager/service/WatchdogService.kt").readText() }
    private val settingsGlassSource by lazy { managerFile("src/main/java/moe/shizuku/manager/settings/SettingsGlassScreen.kt").readText() }
    private val settingsFragmentSource by lazy { managerFile("src/main/java/moe/shizuku/manager/settings/SettingsFragment.kt").readText() }
    private val settingsJavaSource by lazy { managerFile("src/main/java/moe/shizuku/manager/ShizukuSettings.java").readText() }
    private val watchdogWorkerSource by lazy { managerFile("src/main/java/moe/shizuku/manager/service/WatchdogWorker.kt").readText() }
    private val manifestSource by lazy { managerFile("src/main/AndroidManifest.xml").readText() }

    @Test
    fun neverWritesUsbDebuggingToggleAdbEnabled() {
        val sourcesToAudit = mapOf(
            "HomeActivity.kt" to homeActivitySource,
            "AdbStarter.kt" to starterSource,
            "AdbStartWorker.kt" to workerSource,
            "ShizukuStateMachine.kt" to stateMachineSource,
            "ReconnectTrigger.kt" to reconnectSource,
            "BootCompleteReceiver.kt" to bootReceiverSource,
            "ShizukuReceiverStarter.kt" to receiverStarterSource
        )
        for ((name, src) in sourcesToAudit) {
            val codeOnly = src
                .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
                .replace(Regex("//.*"), "")
            assertFalse("$name must never reference Settings.Global.ADB_ENABLED in code", codeOnly.contains("ADB_ENABLED"))
            assertFalse("$name must never write global adb_enabled in code", codeOnly.contains("put global adb_enabled"))
        }
        assertTrue(
            "EnvironmentUtils.putGlobalValueSafely must explicitly refuse ADB_ENABLED writes",
            envUtilsSource.contains("if (key == Settings.Global.ADB_ENABLED) return false")
        )
    }

    @Test
    fun adbStartWorkerAlignsWithUpstreamClosedLoop() {
        assertFalse("allowEnableWifi deadlock must be removed", workerSource.contains("allowEnableWifi"))
        assertFalse("KEY_ALLOW_ENABLE_WIFI must be removed", workerSource.contains("KEY_ALLOW_ENABLE_WIFI"))
        assertFalse("StartupCoordinator.tryBeginStart hard gate must be removed from AdbStartWorker", workerSource.contains("StartupCoordinator.tryBeginStart"))

        assertTrue("Worker must set adb_allowed_connection_time = 0L", workerSource.contains("\"adb_allowed_connection_time\", 0L"))
        assertTrue("Worker must enable adb_wifi_enabled = 1", workerSource.contains("\"adb_wifi_enabled\", 1"))
        assertTrue("Worker must include Samsung 3000L boot stabilization delay", workerSource.contains("3000L"))
        assertTrue("Worker must include maxSamsungResets = 4", workerSource.contains("maxSamsungResets = if (EnvironmentUtils.isSamsung()) 4 else 0"))
        assertTrue("Worker must use 15s mDNS discovery timeout", workerSource.contains("MDNS_DISCOVERY_TIMEOUT_MS = 15_000L"))
        assertTrue("Worker must probe active loopback port on mDNS timeout", workerSource.contains("findActiveLoopbackPort"))
        assertTrue("Worker must use SPECIAL_USE foreground service type when waiting for unlock", workerSource.contains("FOREGROUND_SERVICE_TYPE_SPECIAL_USE"))
        assertTrue("Worker must unregister ContentObserver in finally block", workerSource.contains("} finally {") && workerSource.contains("cr.unregisterContentObserver(obs)"))
        assertTrue("Worker must return Result.retry() on transient failure", workerSource.contains("Result.retry()"))
        assertTrue("Worker must constrain on NetworkType.CONNECTED when Wi-Fi is required", workerSource.contains("NetworkType.CONNECTED"))
    }

    @Test
    fun isWifiRequiredChecksActualOpenPortInTcpMode() {
        val body = envUtilsSource.substringAfter("fun isWifiRequired(")
        assertFalse(
            "isWifiRequired must not unconditionally return false just because tcpMode is true",
            body.contains("if (ShizukuSettings.getTcpMode()) return false")
        )
        assertTrue(
            "isWifiRequired must verify desiredPort is actually open when tcpMode is true",
            body.contains("if (ShizukuSettings.getTcpMode())") && body.contains("AdbPortProber.isPortOpen")
        )
    }

    @Test
    fun reconnectTriggerIsPortedAndInstalledInApplication() {
        assertTrue(reconnectSource.contains("registerDefaultNetworkCallback"))
        assertTrue(reconnectSource.contains("TRANSPORT_WIFI"))
        assertTrue(reconnectSource.contains("NET_CAPABILITY_NOT_SUSPENDED"))
        assertTrue(reconnectSource.contains("ShizukuReceiverStarter.start"))
        assertTrue(reconnectSource.contains("restoreWirelessDebuggingIfDropped"))
        assertTrue("ShizukuApplication must install ReconnectTrigger", appSource.contains("ReconnectTrigger.install(this)"))
    }

    @Test
    fun watchdogAndBootPreserveRootRetryAndUpstreamRevival() {
        assertFalse(
            "WatchdogService must not cap restarts at StartupCoordinator.MAX_AUTO_RETRIES",
            watchdogSource.contains("StartupCoordinator.MAX_AUTO_RETRIES")
        )
        assertTrue("WatchdogService must schedule cooldownRetryJob during cooldown", watchdogSource.contains("cooldownRetryJob"))
        assertTrue("WatchdogService must reset consecutiveCrashes after 60s stability window", watchdogSource.contains("STABILITY_WINDOW_MS = 60_000L"))
        assertTrue("BootCompleteReceiver must handle ACTION_USER_PRESENT", bootReceiverSource.contains("Intent.ACTION_USER_PRESENT"))
        assertTrue("ShizukuReceiverStarter must preserve 8-attempt Root su retry", receiverStarterSource.contains("for (attempt in 1..8)"))
    }

    @Test
    fun manifestDeclaresAllBootActionsAndWorkManagerFgsTypes() {
        assertTrue(manifestSource.contains("android.permission.ACCESS_WIFI_STATE"))
        assertTrue(manifestSource.contains("androidx.work.impl.foreground.SystemForegroundService"))
        assertTrue(manifestSource.contains("android:foregroundServiceType=\"shortService|specialUse\""))
        assertTrue(manifestSource.contains("android.intent.action.USER_PRESENT"))
        assertTrue(manifestSource.contains("android.intent.action.MY_PACKAGE_REPLACED"))
        assertTrue(manifestSource.contains("android.intent.action.QUICKBOOT_POWERON"))
    }

    @Test
    fun startOnBootTogglePreservesAdbModeAndNeverDisablesBootReceiver() {
        val glassBlock = settingsGlassSource.substringAfter("settings_start_on_boot").substringBefore("settings_watchdog")
        assertFalse(
            "SettingsGlassScreen must not disable BootCompleteReceiver via setComponentEnabled(bootComponent, checked)",
            glassBlock.contains("setComponentEnabled(bootComponent, checked)")
        )
        assertFalse(
            "SettingsGlassScreen must not unconditionally force ROOT launch mode",
            glassBlock.contains("if (checked) {\n                                    ShizukuSettings.setLastLaunchMode(ShizukuSettings.LaunchMethod.ROOT)")
        )
        assertTrue(
            "SettingsGlassScreen must check currentMode before touching Root mode/script",
            glassBlock.contains("val currentMode = ShizukuSettings.getLastLaunchMode()")
        )

        val fragBlock = settingsFragmentSource.substringAfter("startOnBootPreference.onPreferenceChangeListener").substringBefore("watchdogPreference.isChecked")
        assertFalse(
            "SettingsFragment must not disable BootCompleteReceiver via setComponentEnabled(componentName, newValue)",
            fragBlock.contains("setComponentEnabled(componentName, newValue)")
        )
        assertTrue(
            "SettingsFragment must check currentMode before touching Root mode/script",
            fragBlock.contains("val currentMode = ShizukuSettings.getLastLaunchMode()")
        )
    }

    @Test
    fun coldBootStatePersistenceAndUnlockWakeClosedLoop() {
        val keepBootMethod = settingsJavaSource.substringAfter("isKeepStartOnBoot()").substringBefore("setLastLaunchMode")
        assertTrue(
            "isKeepStartOnBoot must default to true matching BootCompleteReceiver enabled=true",
            keepBootMethod.contains("getBoolean(KEEP_START_ON_BOOT, true)")
        )

        val settledStateMethod = settingsJavaSource.substringAfter("setLastSettledState(@NonNull String stateName)").substringBefore("getServerStartedBuild")
        assertFalse(
            "setLastSettledState(\"STOPPED\") must never overwrite LAST_SETTLED_STATE_RUNNING to false",
            settledStateMethod.contains("putBoolean(LAST_SETTLED_STATE_RUNNING, false)")
        )

        assertTrue(
            "ShizukuApplication must dynamically register ACTION_USER_UNLOCKED",
            appSource.contains("Intent.ACTION_USER_UNLOCKED")
        )
        assertTrue(
            "ShizukuApplication must dynamically register ACTION_USER_PRESENT",
            appSource.contains("Intent.ACTION_USER_PRESENT")
        )
        assertTrue(
            "ShizukuApplication must call ReconnectTrigger.onUserUnlocked",
            appSource.contains("ReconnectTrigger.onUserUnlocked(this)")
        )

        assertTrue(
            "AdbStartWorker initial boot delay must check adb_wifi_enabled rather than Android-17-always-true isAdbEnabled()",
            workerSource.contains("Settings.Global.getInt(cr, \"adb_wifi_enabled\", 0) == 1")
        )
        assertTrue(
            "AdbStartWorker.enqueue must preserve RUNNING worker with ExistingWorkPolicy.KEEP",
            workerSource.contains("val policy = if (AdbStarter.keyOfferInFlight || runningNow)")
        )
        assertTrue(
            "WatchdogWorker must use FOREGROUND_SERVICE_TYPE_SPECIAL_USE",
            watchdogWorkerSource.contains("FOREGROUND_SERVICE_TYPE_SPECIAL_USE")
        )
        assertTrue(
            "HomeActivity must include ADB auto-start fallback",
            homeActivitySource.contains("HOME_AUTO_START")
        )
    }

    private fun managerFile(relativePath: String): File {
        var directory: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (directory != null) {
            val direct = File(directory, relativePath)
            if (direct.isFile) return direct
            val fromRoot = File(directory, "manager/$relativePath")
            if (fromRoot.isFile) return fromRoot
            directory = directory.parentFile
        }
        error("Unable to locate manager file: $relativePath")
    }
}
