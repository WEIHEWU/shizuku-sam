@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package moe.shizuku.manager.ui.screen

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.Helps
import moe.shizuku.manager.Manifest
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbRoot
import moe.shizuku.manager.home.showAccessibilityDialog
import moe.shizuku.manager.maxhz.AdbActionRow
import moe.shizuku.manager.maxhz.CenteredAppDialog
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassCard
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.maxhz.GroupHeaderWithToggle
import moe.shizuku.manager.maxhz.RefractiveGlassCard
import moe.shizuku.manager.maxhz.SectionHeader
import moe.shizuku.manager.maxhz.StatusTile
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.service.WatchdogGuard
import moe.shizuku.manager.start.StartFailureKind
import moe.shizuku.manager.start.StartMethodGuard
import moe.shizuku.manager.start.StartStatus
import moe.shizuku.manager.start.StartStatusReporter
import moe.shizuku.manager.start.isDeveloperOptionsEnabled
import moe.shizuku.manager.start.isPermissionPermanentlyDenied
import moe.shizuku.manager.start.localHotspotPermission
import moe.shizuku.manager.start.localNetworkPermission
import moe.shizuku.manager.start.needsLocalHotspotPermissionFor
import moe.shizuku.manager.start.needsLocalNetworkPermissionFor
import moe.shizuku.manager.start.openAdbPortAndStart
import moe.shizuku.manager.start.openAppSettings
import moe.shizuku.manager.start.restoreDeveloperOptions
import moe.shizuku.manager.start.startMethodLabelRes
import moe.shizuku.manager.start.stillInTheWay
import moe.shizuku.manager.start.stopShizuku
import moe.shizuku.manager.starter.Starter
import moe.shizuku.manager.ui.component.stripHtmlTags
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.utils.Diag
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.PermissionOwnership
import moe.shizuku.manager.utils.SettingsHelper
import moe.shizuku.manager.utils.SettingsPage
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.permissionOwnership
import rikka.core.util.ClipboardUtils
import rikka.shizuku.Shizuku
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
fun HomeScreen(bottomPadding: Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val isAmoled = LocalAmoledTheme.current
    val effectiveDark = isDark || isAmoled
    val primaryColor = MaterialTheme.colorScheme.primary

    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var uid by remember { mutableStateOf(if (running) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1) }
    var batteryIgnored by remember {
        mutableStateOf(SettingsHelper.isIgnoringBatteryOptimizations(context))
    }
    var showAdbCommand by remember { mutableStateOf(false) }
    var showStopConfirm by remember { mutableStateOf(false) }
    var permissionOwner by remember { mutableStateOf<PermissionOwnership>(PermissionOwnership.Ours) }
    var permissionWarningDismissed by remember { mutableStateOf<PermissionOwnership?>(null) }
    var rooted by remember { mutableStateOf(false) }
    var adbRootSupported by remember { mutableStateOf(false) }
    var startMethod by remember { mutableStateOf(migrateStartMethodIfNeeded(context)) }
    var fotaAgentInstalled by remember { mutableStateOf(isFotaAgentInstalled(context)) }
    val wirelessSupported = remember { StartMethodGuard.supportsWirelessDebugging() }
    var developerOptionsOn by remember { mutableStateOf(context.isDeveloperOptionsEnabled()) }
    val startStatus by StartStatusReporter.status.collectAsState()

    var headerExpanded by remember { mutableStateOf(false) }
    var launchGroupExpanded by remember { mutableStateOf(false) }
    var isRestartStopping by remember { mutableStateOf(false) }

    LaunchedEffect(startStatus) {
        if ((startStatus as? StartStatus.Failed)?.kind == StartFailureKind.PAIRING) {
            runCatching { context.showAccessibilityDialog() }
                .onSuccess { StartStatusReporter.clear() }
        }
    }

    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val startPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingStartAction
        pendingStartAction = null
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
        if (method == ShizukuSettings.StartMethod.ROOT || method == ShizukuSettings.StartMethod.SYSTEM) {
            action()
            return
        }
        val missing = listOfNotNull(
            localNetworkPermission()?.takeIf { context.needsLocalNetworkPermissionFor(method) },
            localHotspotPermission()?.takeIf { context.needsLocalHotspotPermissionFor(method) }
        ).distinct()
        if (missing.isEmpty()) {
            action()
        } else {
            pendingStartAction = action
            startPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    suspend fun refresh() {
        fotaAgentInstalled = isFotaAgentInstalled(context)
        val configuredMethod = migrateStartMethodIfNeeded(context)
        startMethod = configuredMethod
        if (!isRestartStopping) {
            ShizukuStateMachine.update()
            running = ShizukuStateMachine.isRunning()
        }
        batteryIgnored = SettingsHelper.isIgnoringBatteryOptimizations(context)
        developerOptionsOn = context.isDeveloperOptionsEnabled()
        if (running && !isRestartStopping) {
            StartStatusReporter.clear()
        } else if (!running) {
            val status = StartStatusReporter.status.value
            if (status is StartStatus.Failed &&
                !status.kind.stillInTheWay(
                    wifiConnected = EnvironmentUtils.isWifiConnected(),
                    wirelessDebuggingOn = EnvironmentUtils.isWirelessDebuggingEnabled(),
                    adbPort = EnvironmentUtils.getAdbTcpPort()
                )
            ) {
                Diag.info(TAG, "dropping the start failure whose cause is gone: ${status.kind}")
                StartStatusReporter.clear()
            }
        }

        withContext(Dispatchers.IO) {
            uid = if (running && !isRestartStopping) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
            rooted = if (configuredMethod == ShizukuSettings.StartMethod.ROOT) {
                probeAndWarmRootShell()
            } else {
                Shell.getCachedShell()?.isRoot == true
            }
            adbRootSupported = AdbRoot.isSupported()
        }
    }

    fun triggerStartOrRestart(
        explicitMethod: Int? = null,
        isRestart: Boolean = false,
        reason: String
    ) {
        scope.launch {
            val effectiveMethod = explicitMethod ?: migrateStartMethodIfNeeded(context)
            if (effectiveMethod == ShizukuSettings.StartMethod.ROOT) {
                val hasRoot = probeAndWarmRootShell()
                if (!hasRoot) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.home_root_not_granted_toast),
                        Toast.LENGTH_LONG
                    ).show()
                    StartStatusReporter.failed(context.getString(R.string.start_with_root_failed))
                    return@launch
                }
            }
            if (effectiveMethod == ShizukuSettings.StartMethod.SYSTEM &&
                !ShizukuSettings.getPreferences().contains(ShizukuSettings.Keys.KEY_SYSTEM_START_METHOD)
            ) {
                ShizukuSettings.setSystemStartMethod(ShizukuSettings.SYSTEM_START_EXPLOIT)
            }
            startWithRequiredPermissions(effectiveMethod) {
                scope.launch {
                    val needStopFirst = isRestart ||
                        ShizukuStateMachine.isRunning() ||
                        withContext(Dispatchers.IO) {
                            runCatching { Shizuku.pingBinder() }.getOrDefault(false)
                        }
                    if (needStopFirst) {
                        isRestartStopping = true
                        WatchdogGuard.expectDeath()
                        StartStatusReporter.starting(effectiveMethod)
                        ShizukuStateMachine.set(ShizukuStateMachine.State.STARTING)
                        running = false
                        withContext(Dispatchers.IO) {
                            if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                                runCatching { Shizuku.exit() }
                                var waited = 0L
                                while (runCatching { Shizuku.pingBinder() }.getOrDefault(false) && waited < 2500L) {
                                    delay(50L)
                                    waited += 50L
                                }
                                delay(150L)
                            }
                            if (effectiveMethod == ShizukuSettings.StartMethod.ROOT) {
                                probeAndWarmRootShell()
                            }
                        }
                        isRestartStopping = false
                    } else if (effectiveMethod == ShizukuSettings.StartMethod.ROOT) {
                        probeAndWarmRootShell()
                    }
                    ShizukuReceiverStarter.start(
                        context,
                        forceStart = true,
                        userInitiated = true,
                        startMethod = effectiveMethod,
                        reason = reason
                    )
                    if (effectiveMethod == ShizukuSettings.StartMethod.ROOT) {
                        withContext(Dispatchers.IO) {
                            var waited = 0L
                            while (!runCatching { Shizuku.pingBinder() }.getOrDefault(false) && waited < 8000L) {
                                delay(150L)
                                waited += 150L
                            }
                        }
                        ShizukuStateMachine.update()
                        refresh()
                    }
                }
            }
        }
    }

    fun turnDeveloperOptionsBackOn() {
        ShizukuSettings.setAdbWithoutDeveloperOptions(context, false)
        restoreDeveloperOptions(context)
        scope.launch { refresh() }
    }

    DisposableEffect(Unit) {
        val listener: (ShizukuStateMachine.State) -> Unit = {
            scope.launch { refresh() }
        }
        val prefs = ShizukuSettings.getPreferences()
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ShizukuSettings.Keys.KEY_START_METHOD ||
                key == ShizukuSettings.Keys.KEY_RUNNING_START_METHOD ||
                key == ShizukuSettings.Keys.KEY_FORCE_WIRELESS_DEBUGGING
            ) {
                startMethod = migrateStartMethodIfNeeded(context)
                scope.launch { refresh() }
            }
        }
        ShizukuStateMachine.addListener(listener)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        onDispose {
            ShizukuStateMachine.removeListener(listener)
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { refresh() }
        permissionOwner = readPermissionOwnership(context)
    }

    LaunchedEffect(Unit) {
        refresh()
        permissionOwner = readPermissionOwnership(context)
    }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = 14.dp,
            top = 10.dp,
            end = 14.dp,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "home-header") {
            SectionHeader(
                title = stringResource(R.string.app_name),
                subtitle = stringResource(
                    if (running) R.string.home_header_subtitle_running
                    else R.string.home_header_subtitle_stopped
                ),
                isDark = effectiveDark,
                primaryColor = primaryColor,
                expanded = headerExpanded,
                onToggle = { headerExpanded = !headerExpanded }
            )
        }

        // 权限归属警告（原样保留上游检测逻辑）
        val ownership = permissionOwner
        if (ownership !is PermissionOwnership.Ours && ownership != permissionWarningDismissed) {
            item(key = "perm-warning") {
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    tintColor = MaterialTheme.colorScheme.error,
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (ownership is PermissionOwnership.Other)
                                    R.string.home_dialog_duplicate_app_detected_title
                                else R.string.home_dialog_reboot_required_title
                            ),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (ownership is PermissionOwnership.Other) {
                                stringResource(R.string.home_permission_owned_by, ownership.packageName)
                            } else {
                                stringResource(R.string.home_permission_not_registered)
                            },
                            fontSize = 12.5.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        GlassPillButton(
                            text = stringResource(R.string.action_dismiss),
                            isDark = effectiveDark,
                            style = GlassButtonStyle.Regular,
                            onClick = { permissionWarningDismissed = ownership }
                        )
                    }
                }
            }
        }

        // 启动失败引导卡片（100% 调用上游原生 StartFailureKind 恢复链路）
        (startStatus as? StartStatus.Failed)?.let { failed ->
            item(key = "start-failed") {
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    tintColor = MaterialTheme.colorScheme.error,
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.start_failed)}: ${failed.message.stripHtmlTags()}",
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        val needsDeveloperOptions =
                            failed.kind == StartFailureKind.SETTINGS || failed.kind == StartFailureKind.PAIRING
                        val developerOptionsHidden = needsDeveloperOptions && !developerOptionsOn
                        if (developerOptionsHidden) {
                            Text(
                                text = stringResource(R.string.start_failed_developer_options_off),
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        if (developerOptionsHidden) {
                            GlassPillButton(
                                text = stringResource(R.string.action_turn_on_developer_options),
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { turnDeveloperOptionsBackOn() }
                            )
                        } else if (failed.kind == StartFailureKind.WIFI) {
                            GlassPillButton(
                                text = stringResource(R.string.action_connect_wifi),
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    runCatching {
                                        context.startActivity(SettingsPage.InternetPanel.buildIntent(context))
                                    }
                                }
                            )
                        } else if (failed.kind == StartFailureKind.PORT) {
                            GlassPillButton(
                                text = stringResource(R.string.action_open_adb_port),
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    startWithRequiredPermissions(ShizukuSettings.StartMethod.USB) {
                                        scope.launch { openAdbPortAndStart(context) }
                                    }
                                }
                            )
                        } else if (failed.kind == StartFailureKind.SETTINGS) {
                            GlassPillButton(
                                text = stringResource(R.string.action_open_wireless_debugging),
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    runCatching {
                                        SettingsPage.Developer.HighlightWirelessDebugging.launch(context)
                                    }
                                }
                            )
                        } else if (failed.kind == StartFailureKind.PAIRING) {
                            GlassPillButton(
                                text = stringResource(R.string.action_pair),
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        runCatching { context.showAccessibilityDialog() }
                                    }
                                }
                            )
                        }
                        GlassPillButton(
                            text = stringResource(R.string.action_dismiss),
                            isDark = effectiveDark,
                            style = GlassButtonStyle.Regular,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { StartStatusReporter.clear() }
                        )
                    }
                }
            }
        }

        // 电池优化提醒卡
        if (!batteryIgnored) {
            item(key = "battery-warning") {
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    tintColor = MaterialTheme.colorScheme.error,
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_battery_warning),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        GlassPillButton(
                            text = stringResource(R.string.snackbar_action_fix),
                            isDark = effectiveDark,
                            style = GlassButtonStyle.Prominent(primaryColor),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                SettingsHelper.requestIgnoreBatteryOptimizationsPrivileged(context) {
                                    batteryIgnored = SettingsHelper.isIgnoringBatteryOptimizations(context)
                                }
                            }
                        )
                    }
                }
            }
        }

        // 1. Hero 服务状态液态玻璃主卡（对齐 shizuku-sam 几何圆环水印 + 胶囊徽章 + 3 指标瓷砖）
        item(key = "hero-card") {
            val starting = startStatus is StartStatus.Starting
            val pendingLabel = stringResource(R.string.home_status_pending)
            val runningModeName = when (uid) {
                0 -> "Root"
                2000 -> "ADB"
                1000 -> "System"
                else -> if (running) "UID $uid" else pendingLabel
            }

            RefractiveGlassCard(
                isDark = effectiveDark,
                isBlackNightTheme = isAmoled,
                cornerRadius = 20.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                ) {
                    // 右上角几何圆环水印（与 shizuku-sam 一致）
                    val watermarkColor = if (running) {
                        primaryColor.copy(alpha = if (effectiveDark) 0.22f else 0.14f)
                    } else {
                        (if (effectiveDark) Color(0xFF64748B) else Color(0xFF94A3B8)).copy(alpha = 0.16f)
                    }
                    Canvas(
                        modifier = Modifier
                            .size(108.dp)
                            .align(Alignment.TopEnd)
                            .offset(x = 22.dp, y = 10.dp)
                    ) {
                        val strokeWidth = 8.5.dp.toPx()
                        val radius = (size.minDimension - strokeWidth) / 2f
                        drawCircle(
                            color = watermarkColor,
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        if (running) {
                            val checkPath = Path().apply {
                                moveTo(size.width * 0.30f, size.height * 0.52f)
                                lineTo(size.width * 0.45f, size.height * 0.67f)
                                lineTo(size.width * 0.72f, size.height * 0.37f)
                            }
                            drawPath(
                                path = checkPath,
                                color = watermarkColor,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        } else {
                            drawLine(
                                color = watermarkColor,
                                start = Offset(size.width * 0.5f, size.height * 0.28f),
                                end = Offset(size.width * 0.5f, size.height * 0.54f),
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = watermarkColor,
                                radius = strokeWidth * 0.55f,
                                center = Offset(size.width * 0.5f, size.height * 0.69f)
                            )
                        }
                    }

                    Column(Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when {
                                    running -> stringResource(R.string.status_running_short)
                                    starting -> stringResource(R.string.home_status_starting_short)
                                    else -> stringResource(R.string.status_stopped_short)
                                },
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            val pillBg = if (running) {
                                if (effectiveDark) primaryColor.copy(alpha = 0.22f) else primaryColor.copy(alpha = 0.14f)
                            } else {
                                if (effectiveDark) Color(0x2EF87171) else Color(0xFFFFECE8)
                            }
                            val pillFg = if (running) {
                                primaryColor
                            } else {
                                if (effectiveDark) Color(0xFFF87171) else Color(0xFFE5484D)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(pillBg)
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(pillFg)
                                )
                                Text(
                                    text = if (running) "$runningModeName · v${BuildConfig.VERSION_NAME}" else pendingLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pillFg
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusTile(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.home_status_started_default),
                                value = stringResource(startMethodLabelRes(startMethod)),
                                isAccent = false,
                                ok = running,
                                isDark = effectiveDark,
                                primaryColor = primaryColor
                            )
                            StatusTile(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.home_status_transport_label),
                                value = if (running) transportLabel(context, uid) else stringResource(R.string.status_value_none),
                                isAccent = true,
                                ok = running,
                                isDark = effectiveDark,
                                primaryColor = primaryColor
                            )
                            StatusTile(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.uid_label),
                                value = if (uid < 0) "-" else "$uid",
                                isAccent = running,
                                ok = running,
                                isDark = effectiveDark,
                                primaryColor = primaryColor
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        if (!running) {
                            GlassPillButton(
                                text = stringResource(if (starting) R.string.home_action_starting else R.string.action_start),
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Prominent(primaryColor),
                                enabled = !starting,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    triggerStartOrRestart(
                                        explicitMethod = null,
                                        isRestart = false,
                                        reason = "home-start"
                                    )
                                }
                            )
                            if (starting) {
                                Spacer(Modifier.height(8.dp))
                                GlassPillButton(
                                    text = stringResource(R.string.action_stop),
                                    isDark = effectiveDark,
                                    style = GlassButtonStyle.Danger,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { stopShizuku(context) }
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassPillButton(
                                    text = stringResource(R.string.action_restart),
                                    isDark = effectiveDark,
                                    style = GlassButtonStyle.Prominent(primaryColor),
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        triggerStartOrRestart(
                                            explicitMethod = null,
                                            isRestart = true,
                                            reason = "home-restart"
                                        )
                                    }
                                )
                                GlassPillButton(
                                    text = stringResource(R.string.action_stop),
                                    isDark = effectiveDark,
                                    style = GlassButtonStyle.Danger,
                                    modifier = Modifier.weight(1f),
                                    onClick = { showStopConfirm = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. 启动与无线调试配对中枢卡（100% 原生 Shizuku-Next API）
        item(key = "launch-hub") {
            Column {
                GroupHeaderWithToggle(
                    text = stringResource(
                        if (running) R.string.home_group_channels_running
                        else R.string.home_group_channels_stopped
                    ),
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = launchGroupExpanded,
                    onToggle = { launchGroupExpanded = !launchGroupExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    if (wirelessSupported) {
                        AdbActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_wadb_24),
                            iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF277AF6),
                            title = stringResource(R.string.home_wireless_adb_title),
                            subtitle = if (startStatus is StartStatus.Starting && ShizukuSettings.getForceWirelessDebugging()) {
                                stringResource(R.string.home_wireless_adb_starting_without_wifi)
                            } else {
                                stringResource(R.string.home_wireless_adb_summary)
                            },
                            enabled = !running,
                            groupExpanded = launchGroupExpanded,
                            onClick = {
                                val wirelessMethod = if (ShizukuSettings.getForceWirelessDebugging()) {
                                    ShizukuSettings.StartMethod.WIRELESS_NO_NETWORK
                                } else {
                                    ShizukuSettings.StartMethod.WIRELESS
                                }
                                startWithRequiredPermissions(wirelessMethod) {
                                    ShizukuReceiverStarter.start(
                                        context,
                                        userInitiated = true,
                                        startMethod = wirelessMethod,
                                        reason = "home-wireless"
                                    )
                                }
                            }
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            AdbActionRow(
                                isDark = effectiveDark,
                                icon = painterResource(R.drawable.ic_code_24dp),
                                iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                                title = stringResource(R.string.action_pair),
                                subtitle = stringResource(R.string.home_pair_subtitle),
                                groupExpanded = launchGroupExpanded,
                                onClick = { runCatching { context.showAccessibilityDialog() } }
                            )
                        }
                        AdbActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_action_settings_24dp),
                            iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                            title = stringResource(R.string.action_open_wireless_debugging),
                            subtitle = stringResource(R.string.home_open_wireless_subtitle),
                            groupExpanded = launchGroupExpanded,
                            onClick = {
                                runCatching { SettingsPage.Developer.HighlightWirelessDebugging.launch(context) }
                            }
                        )
                    }
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_root_24dp),
                        iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFF54A45),
                        title = stringResource(R.string.home_root_title),
                        subtitle = stringResource(R.string.home_root_subtitle),
                        enabled = !running,
                        groupExpanded = launchGroupExpanded,
                        onClick = {
                            triggerStartOrRestart(
                                explicitMethod = ShizukuSettings.StartMethod.ROOT,
                                isRestart = false,
                                reason = "home-root"
                            )
                        }
                    )
                    if (fotaAgentInstalled) {
                        AdbActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_shield_24),
                            iconTint = if (effectiveDark) Color(0xFFC084FC) else Color(0xFF9333EA),
                            title = stringResource(R.string.home_system_title),
                            subtitle = stringResource(R.string.home_system_summary),
                            enabled = !running,
                            groupExpanded = launchGroupExpanded,
                            onClick = {
                                triggerStartOrRestart(
                                    explicitMethod = ShizukuSettings.StartMethod.SYSTEM,
                                    isRestart = false,
                                    reason = "home-system"
                                )
                            }
                        )
                    }
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_baseline_link_24),
                        iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                        title = stringResource(R.string.home_usb_adb_title),
                        subtitle = stringResource(R.string.home_usb_adb_summary).stripHtmlTags(),
                        enabled = !running,
                        groupExpanded = launchGroupExpanded,
                        onClick = {
                            ShizukuReceiverStarter.start(
                                context,
                                userInitiated = true,
                                startMethod = ShizukuSettings.StartMethod.USB,
                                reason = "home-usb"
                            )
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_terminal_24),
                        iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFF59E0B),
                        title = stringResource(R.string.intents_adb_command),
                        subtitle = stringResource(R.string.home_adb_command_summary),
                        groupExpanded = launchGroupExpanded,
                        onClick = { showAdbCommand = true }
                    )
                }
            }
        }
    }

    if (showStopConfirm) {
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.home_dialog_stop_title),
            summary = stringResource(R.string.home_dialog_stop_summary),
            onDismissRequest = { showStopConfirm = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showStopConfirm = false }
                )
                GlassPillButton(
                    text = stringResource(android.R.string.ok),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Danger,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showStopConfirm = false
                        stopShizuku(context)
                    }
                )
            }
        }
    }

    if (showAdbCommand) {
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.intents_adb_command),
            onDismissRequest = { showAdbCommand = false }
        ) {
            Text(
                text = Starter.adbCommand,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showAdbCommand = false }
                )
                GlassPillButton(
                    text = stringResource(R.string.intents_copy),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (ClipboardUtils.put(context, Starter.adbCommand)) {
                            Toast.makeText(context, context.getString(R.string.toast_copied_to_clipboard), Toast.LENGTH_SHORT).show()
                        }
                        showAdbCommand = false
                    }
                )
            }
        }
    }
}

private const val TAG = "StartStatus"
private const val FOTA_AGENT_PACKAGE = "com.sdet.fotaagent"

private fun isFotaAgentInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(FOTA_AGENT_PACKAGE, 0) }.isSuccess

@ShizukuSettings.StartMethod
private fun migrateStartMethodIfNeeded(context: Context): Int {
    val current = ShizukuSettings.getStartMethod()
    if (current != ShizukuSettings.StartMethod.SYSTEM) return current
    if (isFotaAgentInstalled(context)) {
        if (!ShizukuSettings.getPreferences().contains(ShizukuSettings.Keys.KEY_SYSTEM_START_METHOD)) {
            ShizukuSettings.setSystemStartMethod(ShizukuSettings.SYSTEM_START_EXPLOIT)
        }
        return current
    }
    val runningAsRoot = ShizukuStateMachine.isRunning() &&
        runCatching { Shizuku.getUid() == 0 }.getOrDefault(false)
    val cachedRoot = Shell.getCachedShell()?.isRoot == true
    val migrated = when {
        runningAsRoot || cachedRoot -> ShizukuSettings.StartMethod.ROOT
        StartMethodGuard.supportsWirelessDebugging() -> ShizukuSettings.StartMethod.WIRELESS
        else -> ShizukuSettings.StartMethod.USB
    }
    ShizukuSettings.setStartMethod(migrated)
    return migrated
}

private suspend fun probeAndWarmRootShell(): Boolean = withContext(Dispatchers.IO) {
    Shell.getCachedShell()?.let { cached ->
        if (!cached.isRoot) runCatching { cached.close() }
    }
    runCatching { Shell.getShell().isRoot }.getOrDefault(false) ||
        AdbRoot.isSupported()
}

private fun transportLabel(context: Context, uid: Int): String = when {
    uid == 0 -> context.getString(R.string.start_method_root)
    uid == 1000 -> context.getString(R.string.start_method_system)
    ShizukuSettings.getRunningStartMethod() in setOf(
        ShizukuSettings.StartMethod.WIRELESS,
        ShizukuSettings.StartMethod.USB
    ) -> when (ShizukuSettings.getLastAdbTransport()) {
        ShizukuSettings.ADB_TRANSPORT_TCP -> context.getString(R.string.home_status_adb_usb)
        ShizukuSettings.ADB_TRANSPORT_TLS -> context.getString(R.string.home_status_adb_wireless)
        else -> context.getString(R.string.transport_adb)
    }
    else -> context.getString(R.string.transport_adb)
}

private fun readPermissionOwnership(context: Context): PermissionOwnership {
    val manager = context.packageManager
    val owner = runCatching {
        manager.getPermissionInfo(Manifest.permission.API_V23, 0).packageName
    }.getOrNull()
    val groupResolved = runCatching {
        manager.getPermissionGroupInfo(Manifest.permission_group.API, 0)
    }.isSuccess

    return permissionOwnership(context.packageName, owner, groupResolved)
}
