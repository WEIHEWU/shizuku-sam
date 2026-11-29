package moe.shizuku.manager.adb

import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.Observer
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.maxhz.MaxHzShell
import moe.shizuku.manager.service.WatchdogService
import moe.shizuku.manager.starter.Starter
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.StartupCoordinator
import rikka.shizuku.Shizuku
import java.io.File
import java.net.ConnectException
import java.util.concurrent.atomic.AtomicBoolean

object AdbStarter {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val enableTcpInFlight = AtomicBoolean(false)

    @Volatile
    var keyOfferInFlight: Boolean = false

    fun buildSelfHardeningCommand(context: Context): String {
        val pkg = context.packageName
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val libPath = File(nativeDir, "libshizuku.so").absolutePath
        return buildString {
            append("cmd appops set $pkg ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null; ")
            append("appops set $pkg ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null; ")
            append("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>/dev/null; ")
            append("dumpsys deviceidle whitelist +$pkg 2>/dev/null; ")
            append("cmd appops set $pkg SYSTEM_ALERT_WINDOW allow 2>/dev/null; ")
            append("cmd appops set $pkg GET_USAGE_STATS allow 2>/dev/null; ")
            append("cmd appops set $pkg SCHEDULE_EXACT_ALARM allow 2>/dev/null; ")
            append("cmd appops set $pkg RUN_IN_BACKGROUND allow 2>/dev/null; ")
            append("cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow 2>/dev/null; ")
            append("cmd appops set $pkg SYSTEM_EXEMPT_FROM_SUSPENSION allow 2>/dev/null; ")
            append("cmd appops set $pkg SYSTEM_EXEMPT_FROM_HIBERNATION allow 2>/dev/null; ")
            append("am set-inactive $pkg false 2>/dev/null; ")
            append("am set-standby-bucket $pkg active 2>/dev/null; ")
            append("cp $libPath /data/local/tmp/shizuku 2>/dev/null && chmod 755 /data/local/tmp/shizuku 2>/dev/null; ")
            append("true")
        }
    }

    private fun execRootLines(vararg lines: String): Shell.Result? {
        return try {
            Shell.cmd(*lines).exec()
        } catch (_: Throwable) {
            null
        }
    }

    private fun waitPortOpen(port: Int, maxWaitMs: Long, stepMs: Long = 200L): Boolean {
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            if (AdbPortProber.isPortOpen(port, 200)) return true
            try {
                Thread.sleep(stepMs)
            } catch (_: InterruptedException) {
                return AdbPortProber.isPortOpen(port, 200)
            }
        }
        return AdbPortProber.isPortOpen(port, 200)
    }

    fun enableAdbTcpAsync(port: Int = 5555) {
        backgroundScope.launch {
            enableAdbTcp(port)
        }
    }

    /**
     * 仅在 Root 模式下持久化配置 `service.adb.tcp.port`、`persist.adb.tcp.port` 及三星 `adb.network.port` 为 `5555`。
     * 若当前已有 `uid == 2000` (ADB) 服务运行则拒绝重启 `adbd`，防止误杀正运行于 `adbd` cgroup 的 `shizuku_server`。
     */
    fun enableAdbTcp(port: Int = 5555): Boolean {
        if (port !in 1..65535) return false
        if (runCatching { Shizuku.pingBinder() && Shizuku.getUid() == 2000 }.getOrDefault(false)) {
            Log.w("AdbStarter", "enableAdbTcp skipped: refusing to restart adbd while uid 2000 shizuku_server is running")
            StartupCoordinator.recordEvent("TCP_ENABLE", "skip=uid2000 port=$port")
            return false
        }
        if (!Shell.getShell().isRoot) {
            Log.w("AdbStarter", "enableAdbTcp skipped: root shell unavailable")
            StartupCoordinator.recordEvent("TCP_ENABLE", "skip=no_root port=$port")
            return false
        }
        if (!enableTcpInFlight.compareAndSet(false, true)) {
            return AdbPortProber.isPortOpen(port, 250)
        }
        return try {
            runCatching {
                if (AdbPortProber.isPortOpen(port, 250)) {
                    execRootLines("setprop persist.adb.tcp.port $port")
                    StartupCoordinator.recordEvent("TCP_ENABLE", "port=$port open=true alreadyOpen=true")
                    return@runCatching true
                }

                val propRes = execRootLines(
                    "setprop service.adb.tcp.port $port",
                    "setprop persist.adb.tcp.port $port",
                    "setprop adb.network.port $port"
                )
                val ctlRes = execRootLines("setprop ctl.restart adbd")
                var isOpen = waitPortOpen(port, maxWaitMs = 800L)
                var fallbackTried = false
                var fallbackOk: Boolean? = null
                if (!isOpen) {
                    fallbackTried = true
                    val stopStartRes = execRootLines("stop adbd", "sleep 0.2", "start adbd")
                    fallbackOk = stopStartRes?.isSuccess
                    isOpen = waitPortOpen(port, maxWaitMs = 1000L)
                }

                val svcPort = execRootLines("getprop service.adb.tcp.port")?.out?.firstOrNull()?.trim().orEmpty()
                val adbdState = execRootLines("getprop init.svc.adbd")?.out?.firstOrNull()?.trim().orEmpty()
                val summary = "port=$port open=$isOpen propOk=${propRes?.isSuccess} ctlOk=${ctlRes?.isSuccess} fallback=$fallbackTried($fallbackOk) svcPort=$svcPort adbd=$adbdState"
                Log.i("AdbStarter", "enableAdbTcp result: $summary")
                StartupCoordinator.recordEvent("TCP_ENABLE", summary)
                isOpen
            }.onFailure {
                Log.w("AdbStarter", "Failed to enable ADB TCP mode on port $port", it)
                StartupCoordinator.recordEvent("TCP_ENABLE", "port=$port error=${it.javaClass.simpleName}:${it.message}")
            }.getOrDefault(false)
        } finally {
            enableTcpInFlight.set(false)
        }
    }

    suspend fun startAdb(
        context: Context,
        port: Int,
        log: ((String) -> Unit)? = null
    ) = startAdb(context, "127.0.0.1", port, log)

    suspend fun startAdb(
        context: Context,
        host: String?,
        port: Int,
        log: ((String) -> Unit)? = null
    ) {
        if (port !in 1..65535) return
        val explicitFallbackHost = host?.trim()?.takeIf {
            it.isNotEmpty() && !LocalNetworkGate.isLoopbackHost(it)
        }
        var activeHost = "127.0.0.1"

        suspend fun AdbClient.runCommand(cmd: String) {
            command(cmd) { log?.invoke(String(it)) }
        }

        try {
            ShizukuStateMachine.set(ShizukuStateMachine.State.STARTING)
            log?.invoke("Starting with wireless adb in port $port...\n")

            withContext(Dispatchers.IO) {
                val key = runCatching {
                    AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
                }.getOrElse {
                    if (it is CancellationException) throw it
                    throw AdbKeyException(it)
                }

                // Only ask an existing root (uid 0) server to exit via fast Binder IPC so
                // shell (uid 2000) starter does not hit EPERM when killing uid 0 shizuku_server.
                if (runCatching { Shizuku.pingBinder() && Shizuku.getUid() == 0 }.getOrDefault(false)) {
                    runCatching { Shizuku.exit() }
                    delay(150)
                }

                val tcpMode = ShizukuSettings.getTcpMode()
                val tcpPort = ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555
                var activePort = port
                var currentFallbackHost = explicitFallbackHost

                // Pre-launch TCP switch (upstream ShizukuPlus alignment, hardened for Samsung One UI 9 / Android 17):
                // Switch adbd to persistent 127.0.0.1:$tcpPort BEFORE launching shizuku_server so adbd restart
                // can never SIGKILL a uid 2000 server in adbd's cgroup, while allowing offline / no-Wi-Fi launches later.
                if (tcpMode && activePort != tcpPort) {
                    if (AdbPortProber.isPortOpen(tcpPort, 200, caller = "AdbStarter.preCheckTcp", context = context)) {
                        log?.invoke("TCP port $tcpPort is already open on 127.0.0.1, switching directly...\n")
                        activePort = tcpPort
                        activeHost = "127.0.0.1"
                        currentFallbackHost = null
                    } else {
                        StartupCoordinator.recordConnectTarget(activeHost, activePort, "AdbStarter.switchTcp")
                        log?.invoke("Connecting on port $activePort...\n")
                        val (initialClient, initialConnectedHost) = connectLoopbackThenOptionalFallback(
                            fallbackHost = currentFallbackHost,
                            port = activePort,
                            key = key,
                            log = log
                        )
                        initialClient.use { adbClient ->
                            log?.invoke("Connected on $initialConnectedHost:$activePort, switching adbd to TCP port $tcpPort...\n")
                            // Satisfy Android 17 MANAGE_DEBUGGING requirement via uid 2000 shell before restarting adbd
                            runCatching {
                                adbClient.command("shell:settings put global adb_enabled 1 2>/dev/null; settings put global adb_allowed_connection_time 0 2>/dev/null; true")
                            }
                            runCatching {
                                adbClient.command("tcpip:$tcpPort") { log?.invoke(String(it)) }
                            }.onFailure { err ->
                                if (err is CancellationException) throw err
                            }
                        }

                        var tcpOpened = false
                        for (i in 1..10) {
                            delay(250)
                            if (AdbPortProber.isPortOpen(tcpPort, 250, caller = "AdbStarter.waitTcp", context = context)) {
                                tcpOpened = true
                                break
                            }
                        }

                        if (!tcpOpened && runCatching { MaxHzShell.isRootAvailable() }.getOrDefault(false)) {
                            log?.invoke("Applying Root TCP port $tcpPort fallback...\n")
                            tcpOpened = enableAdbTcp(tcpPort)
                        }

                        if (tcpOpened || AdbPortProber.isPortOpen(tcpPort, 300, caller = "AdbStarter.verifyTcp", context = context)) {
                            activePort = tcpPort
                            activeHost = "127.0.0.1"
                            currentFallbackHost = null
                            StartupCoordinator.recordEvent("TCP_SWITCH", "port=$tcpPort open=true")
                        } else {
                            log?.invoke("TCP port $tcpPort not open; rediscovering wireless TLS port...\n")
                            StartupCoordinator.recordEvent("TCP_SWITCH", "port=$tcpPort open=false fallback=tls")
                            if (EnvironmentUtils.canToggleAdb(context)) {
                                EnvironmentUtils.putGlobalLongSafely(context, "adb_allowed_connection_time", 0L)
                                EnvironmentUtils.putGlobalIntSafely(context, "adb_wifi_enabled", 1)
                            }
                            val newTlsPort = rediscoverWirelessPort(context, timeoutMs = 6000L)
                            if (newTlsPort in 1..65535) {
                                activePort = newTlsPort
                                activeHost = "127.0.0.1"
                            }
                        }
                    }
                }

                StartupCoordinator.recordConnectTarget(activeHost, activePort, "AdbStarter.startAdb")
                Log.i("AdbStarter", "Connecting to $activeHost:$activePort to launch starter")
                log?.invoke("Connecting on port $activePort...\n")
                val (client, connectedHost) = connectLoopbackThenOptionalFallback(
                    fallbackHost = currentFallbackHost,
                    port = activePort,
                    key = key,
                    log = log
                )
                client.use { adbClient ->
                    activeHost = connectedHost
                    log?.invoke("Successfully connected on $connectedHost:$activePort\n")
                    adbClient.runCommand("shell:${Starter.internalCommand}")

                    // Non-disruptive self-privilege grant on uid 2000 session (never setprop/tcpip/restart adbd here)
                    runCatching {
                        val pkg = context.packageName
                        adbClient.command("shell:cmd appops set $pkg ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null; pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>/dev/null; settings put global adb_allowed_connection_time 0 2>/dev/null; true")
                    }

                    ShizukuSettings.setLastHost(activeHost)
                    ShizukuSettings.setLastPort(activePort)
                    ShizukuSettings.setLastLaunchMode(ShizukuSettings.LaunchMethod.ADB)
                    ShizukuSettings.setLastSettledStateRunning(true)
                    ShizukuStateMachine.update()
                }

                val appCtx = context.applicationContext
                if (ShizukuSettings.getWatchdog()) {
                    runCatching { WatchdogService.start(appCtx) }
                }
                backgroundScope.launch {
                    delay(1500)
                    runCatching { MaxHzShell.exec(buildSelfHardeningCommand(appCtx)) }
                }
            }
        } catch (e: Throwable) {
            if (ShizukuStateMachine.get() == ShizukuStateMachine.State.STARTING) {
                ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPED)
            }
            ShizukuStateMachine.update()
            throw e
        } finally {
            if (ShizukuSettings.getAutoDisableUsbDebugging() && EnvironmentUtils.canToggleAdb(context)) {
                EnvironmentUtils.putGlobalIntSafely(context, "adb_wifi_enabled", 0)
            }
        }
    }

    private suspend fun rediscoverWirelessPort(context: Context, timeoutMs: Long = 6000L): Int {
        val quickHit = AdbPortProber.findActiveLoopbackPort(
            context = context,
            timeoutMs = 200,
            caller = "AdbStarter.rediscover",
            forceRefresh = true
        )
        if (quickHit in 1..65535) return quickHit

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return -1

        return withTimeoutOrNull(timeoutMs) {
            callbackFlow<Int> {
                val adbMdns = AdbMdns(context.applicationContext, AdbMdns.TLS_CONNECT, Observer { (_, p) ->
                    if (p in 1..65535) {
                        trySend(p)
                    }
                })
                withContext(Dispatchers.Main) {
                    adbMdns.start()
                }
                val pollJob = launch(Dispatchers.IO) {
                    while (isActive) {
                        val hit = AdbPortProber.findActiveLoopbackPort(
                            context = context,
                            timeoutMs = 200,
                            caller = "AdbStarter.rediscoverPoll",
                            forceRefresh = true
                        )
                        if (hit in 1..65535) {
                            trySend(hit)
                            break
                        }
                        delay(400)
                    }
                }
                awaitClose {
                    pollJob.cancel()
                    adbMdns.stop()
                }
            }.first()
        } ?: -1
    }

    suspend fun stopTcp(context: Context, port: Int, host: String? = "127.0.0.1") {
        if (port !in 1..65535) return
        val targetHost = AdbPortProber.resolveConnectHost(host)
        if (!LocalNetworkGate.checkOrSkip(
                caller = "AdbStarter.stopTcp",
                port = port,
                context = context,
                isBackground = true,
                host = targetHost
            )
        ) {
            return
        }
        runCatching {
            if (EnvironmentUtils.canToggleAdb(context)) {
                EnvironmentUtils.putGlobalLongSafely(context, "adb_allowed_connection_time", 0L)
            }

            if (!EnvironmentUtils.isAdbEnabled()) {
                throw IllegalStateException("ADB is not enabled")
            }

            ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPING)
            val key = AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
            val explicitFallbackHost = host?.trim()?.takeIf {
                it.isNotEmpty() && !LocalNetworkGate.isLoopbackHost(it)
            }
            withContext(Dispatchers.IO) {
                Log.i("AdbStarter", "Connecting to 127.0.0.1:$port to stop TCP mode")
                val (client, _) = connectLoopbackThenOptionalFallback(explicitFallbackHost, port, key)
                client.use { adbClient ->
                    adbClient.command("usb:")
                }
            }
        }.onFailure {
            if (EnvironmentUtils.getLiveAdbTcpPort() > 0) {
                ShizukuStateMachine.update()
                withContext(Dispatchers.Main) {
                    val message = when (it) {
                        is AdbKeyException -> context.getString(R.string.adb_error_key_store)
                        else -> it.message
                    }
                    Toast.makeText(context, context.getString(R.string.adb_error_stop_tcp) + ". ${message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private suspend fun connectLoopbackThenOptionalFallback(
        fallbackHost: String?,
        port: Int,
        key: AdbKey,
        log: ((String) -> Unit)? = null
    ): Pair<AdbClient, String> {
        val loopbackClient = AdbClient("127.0.0.1", port, key)
        try {
            connectWithRetry(loopbackClient)
            return loopbackClient to "127.0.0.1"
        } catch (e: ConnectException) {
            runCatching { loopbackClient.close() }
            if (fallbackHost.isNullOrBlank()) throw e
            Log.w("AdbStarter", "127.0.0.1:$port refused connection after retries, trying fallback host $fallbackHost:$port")
            log?.invoke("127.0.0.1:$port refused, trying fallback host $fallbackHost:$port...\n")
            val fallbackClient = AdbClient(fallbackHost, port, key)
            try {
                fallbackClient.connect(
                    onKeyOffered = { keyOfferInFlight = true },
                    onKeyOfferDone = { keyOfferInFlight = false }
                )
                return fallbackClient to fallbackHost
            } catch (fallbackErr: Throwable) {
                runCatching { fallbackClient.close() }
                throw fallbackErr
            }
        } catch (e: Throwable) {
            runCatching { loopbackClient.close() }
            throw e
        }
    }

    private suspend fun connectWithRetry(client: AdbClient) {
        var delayTime = 500L
        val maxAttempts = 8
        for (attempt in 1..maxAttempts) {
            try {
                if (attempt > 1) {
                    delay(delayTime)
                    delayTime = (delayTime * 1.5).toLong().coerceAtMost(3000L) // Exponential backoff up to 3s
                }
                client.connect(
                    onKeyOffered = { keyOfferInFlight = true },
                    onKeyOfferDone = { keyOfferInFlight = false }
                )
                break
            } catch (e: Exception) {
                if (attempt == maxAttempts || e is CancellationException || e is LocalNetworkGate.LocalNetworkPermissionException) {
                    throw e
                }
            }
        }
    }
}
