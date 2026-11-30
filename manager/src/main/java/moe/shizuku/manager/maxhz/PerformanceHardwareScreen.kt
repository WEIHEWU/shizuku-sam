package moe.shizuku.manager.maxhz

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.appLabel
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.utils.AccessibilityHelper
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PerformanceHardwareScreen(bottomPadding: Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val isDark = LocalIsDarkTheme.current
    val isAmoled = LocalAmoledTheme.current
    val effectiveDark = isDark || isAmoled
    val primaryColor = MaterialTheme.colorScheme.primary

    var busy by remember { mutableStateOf(false) }

    // 1. 三档调度状态 (0=默认, 1=省电高刷, 2=游戏满血)
    var saverEnabled by remember { mutableStateOf(MaxHzPrefs.compatibleSaverEnabled(context)) }
    var superPerfEnabled by remember { mutableStateOf(MaxHzPrefs.superPerformanceEnabled(context)) }
    val currentMode = when {
        superPerfEnabled -> 2
        saverEnabled -> 1
        else -> 0
    }

    // 2. 硬件与电池健康
    var passThroughEnabled by remember { mutableStateOf(MaxHzPrefs.passThroughEnabled(context)) }
    var batteryProtectionEnabled by remember { mutableStateOf(MaxHzPrefs.batteryProtectionEnabled(context)) }
    var batteryLimit by remember { mutableIntStateOf(MaxHzPrefs.batteryLimit(context)) }
    var batteryRecharge by remember { mutableIntStateOf(MaxHzPrefs.batteryRecharge(context)) }
    var outdoorMode by remember { mutableStateOf(false) }

    // 3. 游戏自动高刷 & FPS 浮窗
    var gameAutoEnabled by remember { mutableStateOf(MaxHzPrefs.gameAutoPerformanceEnabled(context)) }
    var gameTargetProfile by remember { mutableStateOf(MaxHzPrefs.gameAutoTargetProfile(context)) }
    var gameThermalRelaxed by remember { mutableStateOf(MaxHzPrefs.gameAutoThermalRelaxed(context)) }
    var gameBypassCharge by remember { mutableStateOf(MaxHzPrefs.gameAutoBypassCharge(context)) }
    var gameExitDelay by remember { mutableIntStateOf(MaxHzPrefs.gameAutoPerformanceExitDelaySeconds(context)) }
    var gamePackages by remember { mutableStateOf(MaxHzPrefs.gameAutoPerformancePackages(context)) }
    var fpsOverlayRunning by remember { mutableStateOf(MaxHzPrefs.fpsMonitorRunning(context)) }

    // 4. 后台休眠与系统维护
    var tombstoneEnabled by remember { mutableStateOf(MaxHzPrefs.mTombstoneEnabled(context)) }
    var quickDozeEnabled by remember { mutableStateOf(MaxHzPrefs.quickDozeEnabled(context)) }
    var quickDozeMinutes by remember { mutableIntStateOf(MaxHzPrefs.quickDozeMaintenanceMinutes(context)) }
    var quickDozeNoMaint by remember { mutableStateOf(MaxHzPrefs.quickDozeNoMaintenance(context)) }
    var autostartLimitEnabled by remember { mutableStateOf(MaxHzPrefs.mAutostartLimitEnabled(context)) }
    var locationThrottleEnabled by remember { mutableStateOf(MaxHzPrefs.mLocationThrottleEnabled(context)) }
    var scanGuardEnabled by remember { mutableStateOf(MaxHzPrefs.scanGuardEnabled(context)) }
    var nightWakeupEnabled by remember { mutableStateOf(MaxHzPrefs.nightWakeupGuardEnabled(context)) }
    var nightWakeupPackages by remember { mutableStateOf(MaxHzPrefs.nightWakeupGuardPackages(context)) }
    var forceResizable by remember {
        mutableStateOf(
            runCatching {
                Settings.Global.getInt(context.contentResolver, "force_resizable_activities", 0) == 1
            }.getOrDefault(false)
        )
    }

    val aotState by AotCompileService.stateFlow.collectAsState()

    // 分组说明展开状态（对齐 shizuku-sam 方案 B）
    var headerExpanded by remember { mutableStateOf(false) }
    var modeExpanded by remember { mutableStateOf(false) }
    var hwExpanded by remember { mutableStateOf(false) }
    var bgExpanded by remember { mutableStateOf(false) }
    var actionsExpanded by remember { mutableStateOf(false) }

    // 弹窗状态
    var showBatteryLimitDialog by remember { mutableStateOf(false) }
    var showGameConfigDialog by remember { mutableStateOf(false) }
    var showQuickDozeDialog by remember { mutableStateOf(false) }
    var showNightGuardDialog by remember { mutableStateOf(false) }
    var showAotDialog by remember { mutableStateOf(false) }
    var showAotAppPickerDialog by remember { mutableStateOf(false) }
    var showGeekLabDialog by remember { mutableStateOf(false) }
    var showDozeWhitelistDialog by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogText by remember { mutableStateOf("") }

    fun refreshLocalState() {
        saverEnabled = MaxHzPrefs.compatibleSaverEnabled(context)
        superPerfEnabled = MaxHzPrefs.superPerformanceEnabled(context)
        passThroughEnabled = MaxHzPrefs.passThroughEnabled(context)
        batteryProtectionEnabled = MaxHzPrefs.batteryProtectionEnabled(context)
        batteryLimit = MaxHzPrefs.batteryLimit(context)
        batteryRecharge = MaxHzPrefs.batteryRecharge(context)
        gameAutoEnabled = MaxHzPrefs.gameAutoPerformanceEnabled(context)
        gameTargetProfile = MaxHzPrefs.gameAutoTargetProfile(context)
        gameThermalRelaxed = MaxHzPrefs.gameAutoThermalRelaxed(context)
        gameBypassCharge = MaxHzPrefs.gameAutoBypassCharge(context)
        gameExitDelay = MaxHzPrefs.gameAutoPerformanceExitDelaySeconds(context)
        gamePackages = MaxHzPrefs.gameAutoPerformancePackages(context)
        fpsOverlayRunning = MaxHzPrefs.fpsMonitorRunning(context)
        tombstoneEnabled = MaxHzPrefs.mTombstoneEnabled(context)
        quickDozeEnabled = MaxHzPrefs.quickDozeEnabled(context)
        quickDozeMinutes = MaxHzPrefs.quickDozeMaintenanceMinutes(context)
        quickDozeNoMaint = MaxHzPrefs.quickDozeNoMaintenance(context)
        autostartLimitEnabled = MaxHzPrefs.mAutostartLimitEnabled(context)
        locationThrottleEnabled = MaxHzPrefs.mLocationThrottleEnabled(context)
        scanGuardEnabled = MaxHzPrefs.scanGuardEnabled(context)
        nightWakeupEnabled = MaxHzPrefs.nightWakeupGuardEnabled(context)
        nightWakeupPackages = MaxHzPrefs.nightWakeupGuardPackages(context)
        forceResizable = runCatching {
            Settings.Global.getInt(context.contentResolver, "force_resizable_activities", 0) == 1
        }.getOrDefault(false)
    }

    LaunchedEffect(Unit) {
        refreshLocalState()
        outdoorMode = withContext(Dispatchers.IO) {
            runCatching { MaxHzController.readOutdoorModeEnabled(context) }.getOrNull() ?: false
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshLocalState()
        scope.launch {
            outdoorMode = withContext(Dispatchers.IO) {
                runCatching { MaxHzController.readOutdoorModeEnabled(context) }.getOrNull() ?: false
            }
        }
    }

    fun runAction(
        successMsg: String,
        onSuccess: (() -> Unit)? = null,
        block: () -> MaxHzShell.Result
    ) {
        if (busy) return
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) {
                runCatching { block() }.getOrElse {
                    MaxHzShell.Result(-1, "", it.message ?: it.javaClass.simpleName)
                }
            }
            busy = false
            if (result.code == 0) {
                onSuccess?.invoke()
                refreshLocalState()
                MaxHzService.sync(context)
                Toast.makeText(context, successMsg, Toast.LENGTH_SHORT).show()
            } else {
                val reason = result.err.ifBlank { result.out }.ifBlank { "执行失败 (code=${result.code})，请确认 Shizuku 正在运行" }
                Toast.makeText(context, reason.take(120), Toast.LENGTH_LONG).show()
            }
        }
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
        item(key = "hw-header") {
            SectionHeader(
                title = stringResource(R.string.tab_hardware),
                subtitle = "三星 One UI 核心调度、电池健康旁路供电、游戏加速与后台深度休眠中枢",
                isDark = effectiveDark,
                primaryColor = primaryColor,
                expanded = headerExpanded,
                onToggle = { headerExpanded = !headerExpanded }
            )
        }

        if (busy) {
            item(key = "hw-busy") {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // 1. 核心性能调度三档胶囊切换卡
        item(key = "perf-mode") {
            Column {
                GroupHeaderWithToggle(
                    text = "核心性能调度",
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = modeExpanded,
                    onToggle = { modeExpanded = !modeExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    Column(Modifier.padding(14.dp)) {
                        val modes = listOf(
                            Triple(0, "系统默认", "日常均衡"),
                            Triple(1, "省电高刷", "续航优先"),
                            Triple(2, "游戏满血", "满血释放")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            modes.forEach { (mode, label, tag) ->
                                val selected = currentMode == mode
                                val activeBg = when {
                                    !selected -> if (effectiveDark) Color(0x22FFFFFF) else Color(0x73FFFFFF)
                                    mode == 1 -> if (effectiveDark) Color(0xFF132E24) else Color(0xFFE6F8F0)
                                    else -> if (effectiveDark) primaryColor.copy(alpha = 0.24f) else primaryColor.copy(alpha = 0.14f)
                                }
                                val activeBorder = when {
                                    !selected -> if (effectiveDark) TitaniumDark.Hairline else GlassLight.Hairline
                                    mode == 1 -> if (effectiveDark) Color(0x5534D399) else Color(0x4410B981)
                                    else -> if (effectiveDark) primaryColor.copy(alpha = 0.48f) else primaryColor.copy(alpha = 0.32f)
                                }
                                val activeFg = when {
                                    !selected -> MiuixTheme.colorScheme.onSurface
                                    mode == 1 -> if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981)
                                    else -> primaryColor
                                }
                                val subFg = if (selected) activeFg.copy(alpha = 0.85f)
                                else MiuixTheme.colorScheme.onSurfaceVariantSummary

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(activeBg)
                                        .border(1.dp, activeBorder, RoundedCornerShape(14.dp))
                                        .clickable(enabled = !busy) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            when (mode) {
                                                0 -> runAction(
                                                    successMsg = "已切换为系统默认模式",
                                                    onSuccess = {
                                                        MaxHzPrefs.setCompatibleSaverEnabled(context, false)
                                                        MaxHzPrefs.markSuperPerformanceState(context, false)
                                                        MaxHzPrefs.setGameTileMode(context, 0)
                                                    }
                                                ) { MaxHzController.quickSwitchGameDefault() }
                                                1 -> runAction(
                                                    successMsg = "已开启省电自适应 120Hz",
                                                    onSuccess = {
                                                        MaxHzPrefs.setCompatibleSaverEnabled(context, true)
                                                        MaxHzPrefs.markSuperPerformanceState(context, false)
                                                        MaxHzPrefs.setQuickDozeEnabled(context, true)
                                                        MaxHzPrefs.setGameTileMode(context, 1)
                                                    }
                                                ) {
                                                    MaxHzController.quickSwitchGameSaver(
                                                        maintenanceMinutes = quickDozeMinutes,
                                                        noMaintenance = quickDozeNoMaint
                                                    )
                                                }
                                                2 -> runAction(
                                                    successMsg = "已开启游戏满血模式",
                                                    onSuccess = {
                                                        MaxHzPrefs.markSuperPerformanceState(context, true, thermalRelaxed = gameThermalRelaxed)
                                                        MaxHzPrefs.setCompatibleSaverEnabled(context, false)
                                                        MaxHzPrefs.setGameTileMode(context, 2)
                                                    }
                                                ) {
                                                    MaxHzController.quickSwitchGamePerformance(
                                                        thermalRelaxed = gameThermalRelaxed,
                                                        bypassCharge = gameBypassCharge
                                                    )
                                                }
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = activeFg,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (selected) "● $tag" else tag,
                                        fontSize = 11.sp,
                                        color = subFg,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = modeExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            val desc = when (currentMode) {
                                1 -> "开启三星系统省电服务（CPU 70% 限频与后台节制），同时突破 60Hz 锁帧保持 120Hz 自适应高刷。"
                                2 -> "启用固定高性能模式、增强 CPU 响应与 120Hz 高刷，可选联动旁路供电。"
                                else -> "还原三星原厂默认性能调度与自适应刷新率配置。"
                            }
                            Text(
                                text = desc,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. 快捷硬件开关与电池健康卡
        item(key = "quick-switches") {
            Column {
                GroupHeaderWithToggle(
                    text = "硬件开关与电池健康",
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = hwExpanded,
                    onToggle = { hwExpanded = !hwExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_battery_24),
                        iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                        title = "旁路供电 (直供主板)",
                        subtitle = "插电游玩时绕过电池直接供电，大幅降低发热与循环损耗",
                        checked = passThroughEnabled,
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已开启旁路供电" else "已关闭旁路供电",
                                onSuccess = { MaxHzPrefs.setPassThroughEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyPassThroughMode(batteryLimit)
                                else MaxHzController.restorePassThroughMode()
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_shield_24),
                        iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF277AF6),
                        title = "充电上限保护 (${batteryLimit}% / ${batteryRecharge}%)",
                        subtitle = "同步接管三星电池保护阈值，点击此行调参，右侧开关直接启停",
                        badgeText = "调参 ›",
                        checked = batteryProtectionEnabled,
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已启用充电上限保护 ($batteryLimit%)" else "已恢复默认 100% 充电",
                                onSuccess = { MaxHzPrefs.setBatteryProtectionEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyBatteryProtection(batteryLimit, batteryRecharge)
                                else MaxHzController.restoreBatteryProtection()
                            }
                        },
                        onRowClick = { showBatteryLimitDialog = true }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_game_24),
                        iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFF59E0B),
                        title = if (gamePackages.isNotEmpty()) "游戏自动高刷加速 (${gamePackages.size} 款)" else "游戏自动高刷加速",
                        subtitle = "进入名单游戏自动切换满血/省电与旁路供电，退出后延迟恢复",
                        badgeText = "选游戏 ›",
                        checked = gameAutoEnabled,
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            MaxHzPrefs.setGameAutoPerformanceEnabled(context, checked)
                            gameAutoEnabled = checked
                            MaxHzService.sync(context)
                            if (checked && !AccessibilityHelper.isInstantSwitchAlive()) {
                                AccessibilityHelper.openInstantSwitchSettings(context)
                            }
                            Toast.makeText(
                                context,
                                if (checked) "已开启游戏自动加速" else "已关闭游戏自动加速",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onRowClick = { showGameConfigDialog = true }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_chart_24),
                        iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                        title = "实时 FPS 帧率浮窗",
                        subtitle = "在屏幕左上角显示 SurfaceFlinger / 硬件面板实时帧率，支持拖动",
                        checked = fpsOverlayRunning,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (!Settings.canDrawOverlays(context)) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(intent) }
                                    Toast.makeText(context, "请先授予「显示在其他应用上层」权限", Toast.LENGTH_LONG).show()
                                } else {
                                    runCatching { context.startService(Intent(context, MaxHzFpsMonitorService::class.java)) }
                                    MaxHzPrefs.setFpsMonitorRunning(context, true)
                                    fpsOverlayRunning = true
                                }
                            } else {
                                runCatching { context.stopService(Intent(context, MaxHzFpsMonitorService::class.java)) }
                                MaxHzPrefs.setFpsMonitorRunning(context, false)
                                fpsOverlayRunning = false
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_sun_24),
                        iconTint = if (effectiveDark) Color(0xFFFB923C) else Color(0xFFEA580C),
                        title = "户外高亮激发模式",
                        subtitle = "强光下突破常规亮度上限，同步支持下拉快捷磁贴",
                        checked = outdoorMode,
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已开启户外高亮模式" else "已关闭户外高亮模式",
                                onSuccess = { outdoorMode = checked }
                            ) { MaxHzController.setOutdoorMode(checked) }
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_battery_24),
                        iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        title = "电池运行信息与健康度",
                        subtitle = "实时直读电池温度、电压、循环次数、充电保护与旁路供电状态",
                        badgeText = "实时直读",
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onClick = {
                            scope.launch {
                                busy = true
                                val report = withContext(Dispatchers.IO) {
                                    val p = runCatching { MaxHzController.readBatteryProtectionStatus() }.getOrNull()
                                    val pt = runCatching { MaxHzController.readPassThroughStatus() }.getOrNull()
                                    buildString {
                                        append("【充电保护与电池健康】\n")
                                        append(p?.out?.ifBlank { p.err }?.trim() ?: "无法读取（请确认 Shizuku 正在运行）")
                                        append("\n\n【旁路供电状态】\n")
                                        append(pt?.out?.ifBlank { pt.err }?.trim() ?: "无法读取")
                                    }
                                }
                                busy = false
                                infoDialogTitle = "电池运行信息与健康度"
                                infoDialogText = report
                            }
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_cpu_24),
                        iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFF54A45),
                        title = "ART 应用冷启动加速与清理",
                        subtitle = "通过 dex2oat 预编译机器码与清理系统缓存，显著提升冷启动与流畅度",
                        badgeText = if (aotState.isRunning) "编译中 ${aotState.currentStep}/${aotState.total}" else null,
                        badgeColor = primaryColor,
                        groupExpanded = hwExpanded,
                        onClick = { showAotDialog = true }
                    )
                }
            }
        }

        if (aotState.isRunning) {
            item(key = "aot-progress") {
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    tintColor = primaryColor,
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${aotState.title} (${aotState.currentStep}/${aotState.total})",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            GlassPillButton(
                                text = "取消",
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                onClick = { AotCompileService.cancel(context) }
                            )
                        }
                        Text(
                            text = "正在编译：${aotState.currentLabel} · 已用 ${aotState.totalElapsedSec}s",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        if (aotState.total > 0) {
                            LinearProgressIndicator(
                                progress = { aotState.currentStep.toFloat() / aotState.total.toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // 3. 后台与深度休眠卡
        item(key = "background-power") {
            Column {
                GroupHeaderWithToggle(
                    text = "后台与深度休眠",
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = bgExpanded,
                    onToggle = { bgExpanded = !bgExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_shield_24),
                        iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        title = "后台进程休眠（墓碑）",
                        subtitle = "启用 Android 原生 Freezer 冻结后台缓存进程，防止偷跑 CPU",
                        checked = tombstoneEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已开启原生墓碑冻结" else "已恢复默认缓存冻结设置",
                                onSuccess = { MaxHzPrefs.setMTombstoneEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyMTombstoneMode()
                                else MaxHzController.restoreMTombstoneMode()
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_battery_24),
                        iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                        title = "熄屏深度休眠参数",
                        subtitle = if (quickDozeNoMaint) "灭屏快速进入深度 Doze · 免维护窗口"
                        else "灭屏快速进入深度 Doze · 维护间隔约 $quickDozeMinutes 分钟",
                        badgeText = "调参 ›",
                        checked = quickDozeEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已开启快速深度 Doze" else "已恢复系统默认 Doze 参数",
                                onSuccess = { MaxHzPrefs.setQuickDozeEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyQuickDoze(quickDozeMinutes, quickDozeNoMaint)
                                else MaxHzController.restoreQuickDoze()
                            }
                        },
                        onRowClick = { showQuickDozeDialog = true }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_apps_24),
                        iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFF59E0B),
                        title = "限制后台自启",
                        subtitle = "收紧非必要后台应用拉起与链式唤醒",
                        checked = autostartLimitEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已应用后台自启限制" else "已恢复默认自启策略",
                                onSuccess = { MaxHzPrefs.setMAutostartLimitEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyMAutostartLimit()
                                else MaxHzController.restoreMAutostartLimit()
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_search_24),
                        iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                        title = "限制后台定位",
                        subtitle = "降低后台低优先级应用的高频定位唤醒",
                        checked = locationThrottleEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已开启后台定位节流" else "已恢复默认定位间隔",
                                onSuccess = { MaxHzPrefs.setMLocationThrottleEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyMLocationThrottle()
                                else MaxHzController.restoreMLocationThrottle()
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_sync_24),
                        iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF277AF6),
                        title = "限制扫描与同步",
                        subtitle = "关闭息屏后台隐式 Wi-Fi / 蓝牙位置扫描",
                        checked = scanGuardEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已关闭后台静默扫描" else "已恢复默认扫描设置",
                                onSuccess = { MaxHzPrefs.setScanGuardEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyScanGuard()
                                else MaxHzController.restoreScanGuard()
                            }
                        }
                    )
                }
            }
        }

        // 4. 系统优化与维护卡
        item(key = "quick-actions") {
            Column {
                GroupHeaderWithToggle(
                    text = "系统优化与维护",
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = actionsExpanded,
                    onToggle = { actionsExpanded = !actionsExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_window_24),
                        iconTint = if (effectiveDark) Color(0xFFF472B6) else Color(0xFFDB2777),
                        title = "强制所有应用分屏/小窗",
                        subtitle = "解除窗口限制，让所有应用均支持分屏与多任务悬浮小窗",
                        checked = forceResizable,
                        enabled = !busy,
                        groupExpanded = actionsExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已开启强制多窗口/小窗" else "已恢复默认多窗口设置",
                                onSuccess = { forceResizable = checked }
                            ) {
                                if (checked) MaxHzController.keepForceResizableActivities()
                                else MaxHzController.restoreForceResizableActivities()
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_shield_24),
                        iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        title = "息屏异常唤醒护栏 (${nightWakeupPackages.size})",
                        subtitle = "息屏后自动限制名单内高频异常唤醒应用，点击扫描与管理名单",
                        badgeText = "扫描 ›",
                        checked = nightWakeupEnabled,
                        enabled = !busy,
                        groupExpanded = actionsExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) "已开启息屏异常唤醒护栏" else "已解除唤醒护栏限制",
                                onSuccess = { MaxHzPrefs.setNightWakeupGuardEnabled(context, checked) }
                            ) {
                                if (checked) MaxHzController.applyNightWakeupGuard(nightWakeupPackages)
                                else {
                                    val allPkgs = (nightWakeupPackages + MaxHzPrefs.nightWakeupGuardAppliedPackages(context)).distinct()
                                    MaxHzController.restoreNightWakeupGuard(allPkgs)
                                }
                            }
                        },
                        onRowClick = { showNightGuardDialog = true }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_settings_outline_24dp),
                        iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                        title = "极客维护工具箱",
                        subtitle = "一键解除受限设置、Doze 白名单管理、系统调度状态快照与缓存清理",
                        groupExpanded = actionsExpanded,
                        onClick = { showGeekLabDialog = true }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_restore_24),
                        iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFF54A45),
                        title = "一键恢复所有系统原厂默认",
                        subtitle = "还原所有刷新率、省电、Doze、墓碑、充电保护与唤醒护栏修改",
                        enabled = !busy,
                        groupExpanded = actionsExpanded,
                        onClick = { showRestoreConfirmDialog = true }
                    )
                }
            }
        }
    }

    // 充电上限弹窗
    if (showBatteryLimitDialog) {
        var limitText by remember { mutableStateOf(batteryLimit.toString()) }
        var rechargeText by remember { mutableStateOf(batteryRecharge.toString()) }
        CenteredAppDialog(
            show = true,
            title = "充电上限保护配置",
            summary = "选择常用预设或自定义充停/复充阈值",
            onDismissRequest = { showBatteryLimitDialog = false }
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(80 to 75, 85 to 80, 90 to 85).forEach { (l, r) ->
                    FilterChip(
                        selected = limitText == l.toString() && rechargeText == r.toString(),
                        onClick = {
                            limitText = l.toString()
                            rechargeText = r.toString()
                        },
                        label = { Text("$l% / $r%") }
                    )
                }
            }
            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it.filter(Char::isDigit).take(3) },
                label = { Text("停止充电电量 (50~100%)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = rechargeText,
                onValueChange = { rechargeText = it.filter(Char::isDigit).take(3) },
                label = { Text("恢复充电电量 (20~上限-5%)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = "取消",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showBatteryLimitDialog = false }
                )
                GlassPillButton(
                    text = "保存并生效",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val l = (limitText.toIntOrNull() ?: 80).coerceIn(50, 100)
                        val r = (rechargeText.toIntOrNull() ?: (l - 5)).coerceIn(20, (l - 5).coerceAtLeast(20))
                        MaxHzPrefs.setBatteryProtectionConfig(context, l, r)
                        batteryLimit = l
                        batteryRecharge = r
                        showBatteryLimitDialog = false
                        if (batteryProtectionEnabled) {
                            runAction("已更新充电上限为 $l% / 复充 $r%") {
                                MaxHzController.applyBatteryProtection(l, r)
                            }
                        } else {
                            Toast.makeText(context, "已保存阈值：$l% / $r%", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }

    // 游戏自动加速配置弹窗
    if (showGameConfigDialog) {
        GameAutoConfigDialog(
            context = context,
            isDark = effectiveDark,
            primaryColor = primaryColor,
            targetProfile = gameTargetProfile,
            thermalRelaxed = gameThermalRelaxed,
            bypassCharge = gameBypassCharge,
            exitDelay = gameExitDelay,
            packages = gamePackages,
            onDismiss = {
                refreshLocalState()
                MaxHzService.sync(context)
                showGameConfigDialog = false
            }
        )
    }

    // Quick Doze 弹窗
    if (showQuickDozeDialog) {
        var draftNoMaint by remember { mutableStateOf(quickDozeNoMaint) }
        var draftMinutes by remember { mutableFloatStateOf(quickDozeMinutes.toFloat()) }
        var statusText by remember { mutableStateOf<String?>(null) }

        CenteredAppDialog(
            show = true,
            title = "熄屏深度休眠参数",
            summary = "调整深度 Doze 维护窗口与实时状态诊断",
            onDismissRequest = { showQuickDozeDialog = false }
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("免维护窗口 (极度省电)", fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurface)
                        Text(
                            "息屏后不再定时唤醒同步后台消息",
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Switch(checked = draftNoMaint, onCheckedChange = { draftNoMaint = it })
                }
                if (!draftNoMaint) {
                    Text("维护唤醒间隔：${draftMinutes.roundToInt()} 分钟", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
                    Slider(
                        value = draftMinutes,
                        onValueChange = { draftMinutes = it },
                        valueRange = 10f..120f,
                        steps = 10
                    )
                }
                GlassPillButton(
                    text = "查询当前 Doze 实时状态",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching { MaxHzController.readQuickDozeStatus() }.getOrNull()
                            }
                            statusText = res?.out?.ifBlank { res.err }?.trim() ?: "读取失败"
                        }
                    }
                )
                statusText?.let {
                    Text(
                        text = it,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = "关闭",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showQuickDozeDialog = false }
                )
                GlassPillButton(
                    text = "保存并应用",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val mins = draftMinutes.roundToInt().coerceIn(10, 120)
                        MaxHzPrefs.setQuickDozeNoMaintenance(context, draftNoMaint)
                        MaxHzPrefs.setQuickDozeMaintenanceMinutes(context, mins)
                        quickDozeNoMaint = draftNoMaint
                        quickDozeMinutes = mins
                        showQuickDozeDialog = false
                        if (quickDozeEnabled) {
                            runAction("已应用新 Doze 策略") { MaxHzController.applyQuickDoze(mins, draftNoMaint) }
                        } else {
                            Toast.makeText(context, "已保存 Doze 参数", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }

    if (showNightGuardDialog) {
        NightWakeupGuardDialog(
            context = context,
            isDark = effectiveDark,
            primaryColor = primaryColor,
            onDismiss = {
                refreshLocalState()
                MaxHzService.sync(context)
                showNightGuardDialog = false
            }
        )
    }

    if (showAotDialog) {
        CenteredAppDialog(
            show = true,
            title = "ART 应用冷启动加速与清理",
            summary = "通过系统原生 dex2oat 预编译机器码并清理冗余缓存",
            onDismissRequest = { showAotDialog = false }
        ) {
            GlassPillButton(
                text = "系统核心 & 桌面极速编译",
                isDark = effectiveDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    runAction("已完成系统核心与桌面预编译") { MaxHzController.applyMDexopt() }
                }
            )
            GlassPillButton(
                text = "自选应用预编译 (speed-profile / speed)",
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    showAotAppPickerDialog = true
                }
            )
            GlassPillButton(
                text = "所有用户应用后台预编译 (speed-profile)",
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    scope.launch {
                        val apps = withContext(Dispatchers.IO) {
                            val pm = context.packageManager
                            InstalledPackages.all(context, 0)
                                .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
                                .map { it.packageName to appLabel(pm, it) }
                                .sortedBy { it.second }
                        }
                        if (apps.isEmpty()) {
                            Toast.makeText(context, "未找到可编译的用户应用", Toast.LENGTH_SHORT).show()
                        } else {
                            AotCompileService.start(context, "用户应用全量加速", "speed-profile", apps)
                            Toast.makeText(context, "已启动后台编译 (${apps.size} 个应用)", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
            GlassPillButton(
                text = "一键深度清理系统缓存",
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    runAction("已完成系统缓存清理") { MaxHzController.applyMQuickTrim() }
                }
            )
            GlassPillButton(
                text = "重置预编译缓存 (--reset)",
                isDark = effectiveDark,
                style = GlassButtonStyle.Danger,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    runAction("已重置系统预编译缓存") { MaxHzController.restoreMDexopt() }
                }
            )
        }
    }

    if (showAotAppPickerDialog) {
        AotAppPickerDialog(
            context = context,
            isDark = effectiveDark,
            primaryColor = primaryColor,
            onDismiss = { showAotAppPickerDialog = false }
        )
    }

    if (showGeekLabDialog) {
        CenteredAppDialog(
            show = true,
            title = "极客维护工具箱",
            summary = "高阶权限豁免、Doze 白名单与调度诊断",
            onDismissRequest = { showGeekLabDialog = false }
        ) {
            GlassPillButton(
                text = "一键解除受限设置 & 授予自愈权限",
                isDark = effectiveDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showGeekLabDialog = false
                    runAction("已通过特权通道解除受限设置并授予辅助权限") {
                        MaxHzController.grantSupportPermissions()
                    }
                }
            )
            GlassPillButton(
                text = "Doze 电池优化白名单管理",
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showGeekLabDialog = false
                    showDozeWhitelistDialog = true
                }
            )
            GlassPillButton(
                text = "一键深度清理系统缓存",
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showGeekLabDialog = false
                    runAction("已完成系统缓存清理") { MaxHzController.applyMQuickTrim() }
                }
            )
            GlassPillButton(
                text = "查看系统刷新率与调度快照",
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showGeekLabDialog = false
                    scope.launch {
                        busy = true
                        val status = withContext(Dispatchers.IO) {
                            runCatching { MaxHzController.readStatus() }.getOrNull()
                        }
                        busy = false
                        infoDialogTitle = "系统环境与调度状态快照"
                        infoDialogText = status?.out?.ifBlank { status.err }?.trim() ?: "无法读取（请确认 Shizuku 正在运行）"
                    }
                }
            )
        }
    }

    if (showDozeWhitelistDialog) {
        DozeWhitelistDialog(
            context = context,
            isDark = effectiveDark,
            primaryColor = primaryColor,
            onDismiss = { showDozeWhitelistDialog = false }
        )
    }

    if (showRestoreConfirmDialog) {
        CenteredAppDialog(
            show = true,
            title = "恢复所有系统原厂默认",
            summary = "将还原所有刷新率规则、省电模式、Doze 参数、墓碑冻结、充电保护、旁路供电与唤醒护栏，是否继续？",
            onDismissRequest = { showRestoreConfirmDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = "取消",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showRestoreConfirmDialog = false }
                )
                GlassPillButton(
                    text = "确认恢复",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Danger,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showRestoreConfirmDialog = false
                        val allNightPkgs = (nightWakeupPackages + MaxHzPrefs.nightWakeupGuardAppliedPackages(context)).distinct()
                        runAction(
                            successMsg = "已恢复所有系统原厂默认设置",
                            onSuccess = {
                                MaxHzPrefs.setControlEnabled(context, false)
                                MaxHzPrefs.setCompatibleSaverEnabled(context, false)
                                MaxHzPrefs.setQuickDozeEnabled(context, false)
                                MaxHzPrefs.setNightWakeupGuardEnabled(context, false)
                                MaxHzPrefs.setScanGuardEnabled(context, false)
                                MaxHzPrefs.setBatteryProtectionEnabled(context, false)
                                MaxHzPrefs.setPassThroughEnabled(context, false)
                                MaxHzPrefs.setGameAutoPerformanceEnabled(context, false)
                                MaxHzPrefs.clearNightWakeupGuardAppliedPackages(context)
                                MaxHzPrefs.clearMFeatureStates(context)
                                runCatching { context.stopService(Intent(context, MaxHzService::class.java)) }
                                runCatching { context.stopService(Intent(context, MaxHzFpsMonitorService::class.java)) }
                                MaxHzPrefs.setFpsMonitorRunning(context, false)
                            }
                        ) {
                            MaxHzController.restoreAllPublicDefaults(allNightPkgs)
                        }
                    }
                )
            }
        }
    }

    infoDialogTitle?.let { title ->
        CenteredAppDialog(
            show = true,
            title = title,
            onDismissRequest = { infoDialogTitle = null }
        ) {
            Text(
                text = infoDialogText,
                fontSize = 11.5.sp,
                lineHeight = 16.5.sp,
                fontFamily = FontFamily.Monospace,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            )
            GlassPillButton(
                text = "确定",
                isDark = effectiveDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.fillMaxWidth(),
                onClick = { infoDialogTitle = null }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameAutoConfigDialog(
    context: Context,
    isDark: Boolean,
    primaryColor: Color,
    targetProfile: String,
    thermalRelaxed: Boolean,
    bypassCharge: Boolean,
    exitDelay: Int,
    packages: Set<String>,
    onDismiss: () -> Unit
) {
    var profile by remember { mutableStateOf(targetProfile) }
    var thermal by remember { mutableStateOf(thermalRelaxed) }
    var bypass by remember { mutableStateOf(bypassCharge) }
    var delaySec by remember { mutableIntStateOf(exitDelay) }
    var pkgSet by remember { mutableStateOf(packages) }
    var manualPkg by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }

    CenteredAppDialog(
        show = true,
        title = "游戏自动高刷加速配置",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("进入游戏目标档位", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    MaxHzPrefs.GAME_PROFILE_PERFORMANCE to "游戏满血",
                    MaxHzPrefs.GAME_PROFILE_SAVER to "省电高刷",
                    MaxHzPrefs.GAME_PROFILE_DEFAULT to "系统默认"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = profile == key,
                        onClick = {
                            profile = key
                            MaxHzPrefs.setGameAutoTargetProfile(context, key)
                        },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("进游戏自动开启旁路供电", fontSize = 13.5.sp, color = MiuixTheme.colorScheme.onSurface)
                Switch(
                    checked = bypass,
                    onCheckedChange = {
                        bypass = it
                        MaxHzPrefs.setGameAutoBypassCharge(context, it)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("进游戏放宽温控限制", fontSize = 13.5.sp, color = MiuixTheme.colorScheme.onSurface)
                Switch(
                    checked = thermal,
                    onCheckedChange = {
                        thermal = it
                        MaxHzPrefs.setGameAutoThermalRelaxed(context, it)
                    }
                )
            }

            Text("退出游戏恢复延迟", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30, 60, 120).forEach { sec ->
                    FilterChip(
                        selected = delaySec == sec,
                        onClick = {
                            delaySec = sec
                            MaxHzPrefs.setGameAutoPerformanceExitDelaySeconds(context, sec)
                        },
                        label = { Text("${sec}秒") }
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("监控游戏名单 (${pkgSet.size})", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                GlassPillButton(
                    text = "选择已装应用",
                    isDark = isDark,
                    style = GlassButtonStyle.Regular,
                    onClick = { showPicker = true }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = manualPkg,
                    onValueChange = { manualPkg = it.trim() },
                    placeholder = { Text("手动输入包名") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassPillButton(
                    text = "添加",
                    isDark = isDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    enabled = MaxHzPrefs.isValidPackageName(manualPkg),
                    onClick = {
                        MaxHzPrefs.addGameAutoPerformancePackage(context, manualPkg)
                        pkgSet = MaxHzPrefs.gameAutoPerformancePackages(context)
                        manualPkg = ""
                    }
                )
            }

            if (pkgSet.isEmpty()) {
                Text(
                    "尚未添加游戏包名，点击上方按钮选择已安装游戏。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            } else {
                pkgSet.sorted().forEach { pkg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pkg,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                MaxHzPrefs.removeGameAutoPerformancePackage(context, pkg)
                                pkgSet = MaxHzPrefs.gameAutoPerformancePackages(context)
                            }
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "移除")
                        }
                    }
                }
            }
        }
        GlassPillButton(
            text = "完成",
            isDark = isDark,
            style = GlassButtonStyle.Prominent(primaryColor),
            modifier = Modifier.fillMaxWidth(),
            onClick = onDismiss
        )
    }

    if (showPicker) {
        InstalledAppMultiPickerDialog(
            context = context,
            isDark = isDark,
            primaryColor = primaryColor,
            title = "选择游戏应用",
            initialSelected = pkgSet,
            onConfirm = { chosen ->
                MaxHzPrefs.setGameAutoPerformancePackages(context, chosen)
                pkgSet = MaxHzPrefs.gameAutoPerformancePackages(context)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun NightWakeupGuardDialog(
    context: Context,
    isDark: Boolean,
    primaryColor: Color,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var scanOutput by remember { mutableStateOf<String?>(null) }
    var guardPackages by remember { mutableStateOf(MaxHzPrefs.nightWakeupGuardPackages(context)) }
    var showPicker by remember { mutableStateOf(false) }

    CenteredAppDialog(
        show = true,
        title = "息屏异常唤醒扫描与护栏",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassPillButton(
                    text = if (scanning) "扫描中..." else "扫描高频唤醒源",
                    isDark = isDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    enabled = !scanning,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        scope.launch {
                            scanning = true
                            val res = withContext(Dispatchers.IO) {
                                runCatching { MaxHzController.scanNightWakeupSuggestions() }.getOrNull()
                            }
                            scanning = false
                            scanOutput = res?.out?.ifBlank { res.err }?.trim() ?: "扫描失败，请确认 Shizuku 正在运行"
                        }
                    }
                )
                GlassPillButton(
                    text = "管理名单",
                    isDark = isDark,
                    style = GlassButtonStyle.Regular,
                    onClick = { showPicker = true }
                )
            }

            if (scanning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            scanOutput?.let {
                Text(
                    text = it,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }

            Text("当前护栏名单 (${guardPackages.size})", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            if (guardPackages.isEmpty()) {
                Text("暂无已管控包名。", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else {
                guardPackages.forEach { pkg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pkg,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                MaxHzPrefs.removeNightWakeupGuardPackage(context, pkg)
                                guardPackages = MaxHzPrefs.nightWakeupGuardPackages(context)
                                scope.launch(Dispatchers.IO) {
                                    runCatching { MaxHzController.restoreNightWakeupGuardPackage(pkg) }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "移出")
                        }
                    }
                }
            }
        }
        GlassPillButton(
            text = "完成",
            isDark = isDark,
            style = GlassButtonStyle.Prominent(primaryColor),
            modifier = Modifier.fillMaxWidth(),
            onClick = onDismiss
        )
    }

    if (showPicker) {
        InstalledAppMultiPickerDialog(
            context = context,
            isDark = isDark,
            primaryColor = primaryColor,
            title = "选择唤醒护栏应用",
            initialSelected = guardPackages.toSet(),
            onConfirm = { chosen ->
                MaxHzPrefs.setNightWakeupGuardPackages(context, chosen)
                guardPackages = MaxHzPrefs.nightWakeupGuardPackages(context)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun AotAppPickerDialog(
    context: Context,
    isDark: Boolean,
    primaryColor: Color,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf("speed-profile") }
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            InstalledPackages.all(context, 0)
                .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
                .map { it.packageName to appLabel(pm, it) }
                .sortedBy { it.second }
        }
    }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
    }

    CenteredAppDialog(
        show = true,
        title = "自选应用预编译 (${selected.size})",
        onDismissRequest = onDismiss
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == "speed-profile",
                onClick = { mode = "speed-profile" },
                label = { Text("均衡 (speed-profile)") }
            )
            FilterChip(
                selected = mode == "speed",
                onClick = { mode = "speed" },
                label = { Text("极限 (speed)") }
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索应用名或包名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
            items(filtered, key = { it.first }) { (pkg, label) ->
                val checked = pkg in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = if (checked) selected - pkg else selected + pkg
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    AppIcon(pkg)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, fontSize = 13.5.sp, color = MiuixTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pkg, fontSize = 11.5.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassPillButton(
                text = "取消",
                isDark = isDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.weight(1f),
                onClick = onDismiss
            )
            GlassPillButton(
                text = "开始编译",
                isDark = isDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                enabled = selected.isNotEmpty(),
                modifier = Modifier.weight(1f),
                onClick = {
                    val chosen = apps.filter { it.first in selected }
                    AotCompileService.start(context, "自选应用预编译", mode, chosen)
                    Toast.makeText(context, "已开始编译 ${chosen.size} 个应用", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun DozeWhitelistDialog(
    context: Context,
    isDark: Boolean,
    primaryColor: Color,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var whitelist by remember { mutableStateOf<List<String>>(emptyList()) }
    var pkgInput by remember { mutableStateOf("") }

    fun reload() {
        scope.launch {
            loading = true
            val res = withContext(Dispatchers.IO) {
                runCatching { MaxHzController.readDozeWhitelistPackages() }.getOrNull()
            }
            whitelist = res?.out?.lineSequence()
                ?.map { it.trim() }
                ?.filter { it.contains('.') }
                ?.distinct()
                ?.sorted()
                ?.toList()
                .orEmpty()
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    CenteredAppDialog(
        show = true,
        title = "Doze 电池优化白名单 (${whitelist.size})",
        onDismissRequest = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = pkgInput,
                onValueChange = { pkgInput = it.trim() },
                placeholder = { Text("输入包名加入白名单") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            GlassPillButton(
                text = "加入",
                isDark = isDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                enabled = MaxHzPrefs.isValidPackageName(pkgInput),
                onClick = {
                    val target = pkgInput
                    pkgInput = ""
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            MaxHzController.setDozeWhitelistPackage(target, true)
                        }
                        reload()
                    }
                }
            )
        }
        if (loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                items(whitelist, key = { it }) { pkg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pkg,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    MaxHzController.setDozeWhitelistPackage(pkg, false)
                                }
                                reload()
                            }
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "移出")
                        }
                    }
                }
            }
        }
        GlassPillButton(
            text = "关闭",
            isDark = isDark,
            style = GlassButtonStyle.Regular,
            modifier = Modifier.fillMaxWidth(),
            onClick = onDismiss
        )
    }
}

@Composable
internal fun InstalledAppMultiPickerDialog(
    context: Context,
    isDark: Boolean,
    primaryColor: Color,
    title: String,
    initialSelected: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selected by remember { mutableStateOf(initialSelected) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            InstalledPackages.all(context, 0)
                .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
                .map { it.packageName to appLabel(pm, it) }
                .sortedWith(compareByDescending<Pair<String, String>> { it.first in initialSelected }.thenBy { it.second })
        }
    }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
    }

    CenteredAppDialog(
        show = true,
        title = "$title (${selected.size})",
        onDismissRequest = onDismiss
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索应用名或包名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
            items(filtered, key = { it.first }) { (pkg, label) ->
                val checked = pkg in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = if (checked) selected - pkg else selected + pkg
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    AppIcon(pkg)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, fontSize = 13.5.sp, color = MiuixTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pkg, fontSize = 11.5.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassPillButton(
                text = "取消",
                isDark = isDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.weight(1f),
                onClick = onDismiss
            )
            GlassPillButton(
                text = "确定",
                isDark = isDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.weight(1f),
                onClick = { onConfirm(selected) }
            )
        }
    }
}
