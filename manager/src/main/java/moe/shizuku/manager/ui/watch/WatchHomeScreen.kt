package moe.shizuku.manager.ui.watch

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbPairingTutorialActivity
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.start.StartFailureKind
import moe.shizuku.manager.start.StartStatus
import moe.shizuku.manager.start.StartStatusReporter
import moe.shizuku.manager.start.isPermissionPermanentlyDenied
import moe.shizuku.manager.start.localHotspotPermission
import moe.shizuku.manager.start.localNetworkPermission
import moe.shizuku.manager.start.needsLocalHotspotPermissionFor
import moe.shizuku.manager.start.needsLocalNetworkPermissionFor
import moe.shizuku.manager.start.openAppSettings
import moe.shizuku.manager.start.stillInTheWay
import moe.shizuku.manager.start.stopShizuku
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku

@Composable
fun WatchHomeScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var uid by remember { mutableIntStateOf(if (running) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1) }
    var wifiConnected by remember { mutableStateOf(EnvironmentUtils.isWifiConnected()) }
    var showStopConfirm by remember { mutableStateOf(false) }
    var showPairKeypad by remember { mutableStateOf(false) }

    val startStatus by StartStatusReporter.status.collectAsState()
    val starting = startStatus is StartStatus.Starting

    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingAction
        pendingAction = null
        val permanentlyDenied = results
            .filterValues { !it }
            .keys
            .firstOrNull { context.isPermissionPermanentlyDenied(it) }
        if (permanentlyDenied != null) {
            Toast.makeText(
                context,
                context.getString(R.string.permissions_open_settings_hint),
                Toast.LENGTH_LONG
            ).show()
            context.openAppSettings()
            return@rememberLauncherForActivityResult
        }
        action?.invoke()
    }

    fun startWithRequiredPermissions(
        @ShizukuSettings.StartMethod method: Int,
        action: () -> Unit
    ) {
        val missing = listOfNotNull(
            localNetworkPermission()?.takeIf { context.needsLocalNetworkPermissionFor(method) },
            localHotspotPermission()?.takeIf { context.needsLocalHotspotPermissionFor(method) }
        ).distinct()
        if (missing.isEmpty()) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    fun openPairKeypad() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(context, "无线配对需要 Android 11 及以上", Toast.LENGTH_SHORT).show()
            return
        }
        val method = ShizukuSettings.getStartMethod()
        val missing = listOfNotNull(
            localNetworkPermission()?.takeIf {
                context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
            },
            localHotspotPermission()?.takeIf { context.needsLocalHotspotPermissionFor(method) }
        ).distinct()
        if (missing.isEmpty()) {
            showPairKeypad = true
        } else {
            pendingAction = { showPairKeypad = true }
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    suspend fun refresh() {
        ShizukuStateMachine.update()
        running = ShizukuStateMachine.isRunning()
        wifiConnected = EnvironmentUtils.isWifiConnected()
        if (running) {
            StartStatusReporter.clear()
        } else {
            val status = StartStatusReporter.status.value
            if (status is StartStatus.Failed &&
                !status.kind.stillInTheWay(
                    wifiConnected = wifiConnected,
                    wirelessDebuggingOn = EnvironmentUtils.isWirelessDebuggingEnabled(),
                    adbPort = EnvironmentUtils.getAdbTcpPort()
                )
            ) {
                StartStatusReporter.clear()
            }
        }
        uid = withContext(Dispatchers.IO) {
            if (running) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        }
    }

    DisposableEffect(Unit) {
        val listener: (ShizukuStateMachine.State) -> Unit = {
            scope.launch { refresh() }
        }
        ShizukuStateMachine.addListener(listener)
        onDispose { ShizukuStateMachine.removeListener(listener) }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { refresh() }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    WatchScreen {
        // 1. 顶部服务状态大胶囊
        item(key = "status") {
            val statusLabel = when {
                running -> "Shizuku 运行中"
                starting -> "正在启动…"
                else -> "未运行"
            }
            val statusSecondary = when {
                running -> if (uid >= 0) "UID $uid · 服务正常" else "服务正常"
                starting -> "正在连接调试端口"
                else -> "点击下方启动或配对"
            }
            val statusColor = when {
                running -> WatchColors.Emerald
                else -> WatchColors.Amber
            }
            WatchChip(
                label = statusLabel,
                secondary = statusSecondary,
                color = statusColor,
                onClick = { scope.launch { refresh() } }
            )
        }

        // 2. Wi-Fi 状态提醒条（按需显示）
        if (!wifiConnected && !running) {
            item(key = "wifi-warn") {
                WatchChip(
                    label = "未连接 Wi-Fi · 点击设置",
                    secondary = "无线调试启动需先接入 Wi-Fi",
                    color = WatchColors.Amber,
                    onClick = { openWifiSettings(context) }
                )
            }
        } else if (running) {
            item(key = "wifi-tip") {
                WatchChip(
                    label = "可关闭 Wi-Fi 省电",
                    secondary = "服务端仍驻留后台",
                    color = WatchColors.Card,
                    onClick = { openWifiSettings(context) }
                )
            }
        }

        // 3. 启动失败引导胶囊
        (startStatus as? StartStatus.Failed)?.let { failed ->
            item(key = "start-failed") {
                val msg = failed.message.stripHtmlTags().ifBlank { "启动失败" }
                val isPairing = failed.kind == StartFailureKind.PAIRING
                WatchChip(
                    label = if (isPairing) "需要无线配对" else "启动失败（点击忽略）",
                    secondary = msg,
                    color = WatchColors.Amber,
                    onClick = {
                        if (isPairing) {
                            StartStatusReporter.clear()
                            openPairKeypad()
                        } else {
                            StartStatusReporter.clear()
                        }
                    }
                )
            }
        }

        // 4. 启动 / 停止 胶囊
        if (!running) {
            item(key = "start") {
                WatchChip(
                    label = if (starting) "正在启动…" else "启动 Shizuku",
                    secondary = if (starting) "请稍候" else "启动后台特权服务",
                    color = if (starting) WatchColors.Card else WatchColors.Emerald,
                    enabled = !starting,
                    onClick = {
                        startWithRequiredPermissions(ShizukuSettings.getStartMethod()) {
                            ShizukuReceiverStarter.start(
                                context,
                                userInitiated = true,
                                reason = "watch-home-start"
                            )
                        }
                    }
                )
            }
            if (starting) {
                item(key = "stop-starting") {
                    WatchChip(
                        label = "停止",
                        secondary = "中止当前启动流程",
                        color = WatchColors.Error,
                        onClick = { stopShizuku(context) }
                    )
                }
            }
        } else {
            item(key = "stop") {
                WatchChip(
                    label = "停止 Shizuku",
                    secondary = "关闭后台特权服务",
                    color = WatchColors.Card,
                    onClick = { showStopConfirm = true }
                )
            }
        }

        // 5. 无线配对（大键盘弹窗 + 通知栏配对）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            item(key = "pair-keypad") {
                WatchChip(
                    label = "无线配对",
                    secondary = "大号数字键盘输入配对码",
                    onClick = { openPairKeypad() }
                )
            }
            item(key = "pair-notif") {
                WatchChip(
                    label = "通知栏配对",
                    secondary = "使用通知栏快捷输入",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(context, AdbPairingTutorialActivity::class.java))
                        }
                    }
                )
            }
        }

        // 6. 五个二级功能入口
        item(key = "nav-apps") {
            WatchChip(
                label = "应用授权",
                secondary = "管理已授权应用",
                onClick = { navController.navigate(WatchRoutes.APPS) }
            )
        }
        item(key = "nav-optimize") {
            WatchChip(
                label = "流畅度优化",
                secondary = "动画缩放与 ART 编译",
                onClick = { navController.navigate(WatchRoutes.OPTIMIZE) }
            )
        }
        item(key = "nav-freeze") {
            WatchChip(
                label = "安全应用冻结",
                secondary = "停用/恢复非核心预装",
                onClick = { navController.navigate(WatchRoutes.FREEZE) }
            )
        }
        item(key = "nav-battery") {
            WatchChip(
                label = "电池信息",
                secondary = "电量、温度与电流（只读）",
                onClick = { navController.navigate(WatchRoutes.BATTERY) }
            )
        }
        item(key = "nav-settings") {
            WatchChip(
                label = "精简设置",
                secondary = "自启、看门狗与检查更新",
                onClick = { navController.navigate(WatchRoutes.SETTINGS) }
            )
        }
    }

    ConfirmDialog(
        show = showStopConfirm,
        title = "停止 Shizuku？",
        message = "停止后已授权应用将暂时失去特权接口。",
        onCancel = { showStopConfirm = false },
        onConfirm = {
            showStopConfirm = false
            stopShizuku(context)
        }
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && showPairKeypad) {
        WatchPairKeypadDialog(
            show = showPairKeypad,
            onDismiss = { showPairKeypad = false },
            onPaired = {
                showPairKeypad = false
                Toast.makeText(context, "配对成功", Toast.LENGTH_SHORT).show()
                ShizukuReceiverStarter.start(
                    context,
                    userInitiated = true,
                    startMethod = ShizukuSettings.StartMethod.WIRELESS,
                    reason = "watch-pair"
                )
            }
        )
    }
}

private fun openWifiSettings(context: Context) {
    val wifiIntent = Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val opened = runCatching { context.startActivity(wifiIntent) }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
