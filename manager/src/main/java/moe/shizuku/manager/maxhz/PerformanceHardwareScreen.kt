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
                val reason = result.err.ifBlank { result.out }.ifBlank { context.getString(R.string.maxhz_exec_failed, result.code) }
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
                subtitle = stringResource(R.string.maxhz_hw_header_subtitle),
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
                    text = stringResource(R.string.maxhz_group_scheduler),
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
                            Triple(0, stringResource(R.string.maxhz_mode_default), stringResource(R.string.maxhz_mode_default_sub)),
                            Triple(1, stringResource(R.string.maxhz_mode_saver), stringResource(R.string.maxhz_mode_saver_sub)),
                            Triple(2, stringResource(R.string.maxhz_mode_game), stringResource(R.string.maxhz_mode_game_sub))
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
                                                    successMsg = context.getString(R.string.maxhz_mode_default_toast),
                                                    onSuccess = {
                                                        MaxHzPrefs.setCompatibleSaverEnabled(context, false)
                                                        MaxHzPrefs.markSuperPerformanceState(context, false)
                                                        MaxHzPrefs.setGameTileMode(context, 0)
                                                    }
                                                ) { MaxHzController.quickSwitchGameDefault() }
                                                1 -> runAction(
                                                    successMsg = context.getString(R.string.maxhz_mode_saver_toast),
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
                                                    successMsg = context.getString(R.string.maxhz_mode_game_toast),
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
                                1 -> stringResource(R.string.maxhz_mode_saver_desc)
                                2 -> stringResource(R.string.maxhz_mode_game_desc)
                                else -> stringResource(R.string.maxhz_mode_default_desc)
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
                    text = stringResource(R.string.maxhz_group_hardware_battery),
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
                        title = stringResource(R.string.maxhz_bypass_title),
                        subtitle = stringResource(R.string.maxhz_bypass_subtitle),
                        checked = passThroughEnabled,
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_bypass_on_toast else R.string.maxhz_bypass_off_toast),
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
                        title = stringResource(R.string.maxhz_charge_limit_title, batteryLimit, batteryRecharge),
                        subtitle = stringResource(R.string.maxhz_charge_limit_subtitle),
                        badgeText = stringResource(R.string.maxhz_badge_tune),
                        checked = batteryProtectionEnabled,
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = if (checked) context.getString(R.string.maxhz_charge_limit_on_toast, batteryLimit) else context.getString(R.string.maxhz_charge_limit_off_toast),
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
                        title = if (gamePackages.isNotEmpty()) stringResource(R.string.maxhz_game_auto_title_count, gamePackages.size) else stringResource(R.string.maxhz_game_auto_title),
                        subtitle = stringResource(R.string.maxhz_game_auto_subtitle),
                        badgeText = stringResource(R.string.maxhz_badge_pick_games),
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
                                context.getString(if (checked) R.string.maxhz_game_auto_on_toast else R.string.maxhz_game_auto_off_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onRowClick = { showGameConfigDialog = true }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_chart_24),
                        iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                        title = stringResource(R.string.maxhz_fps_title),
                        subtitle = stringResource(R.string.maxhz_fps_subtitle),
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
                                    Toast.makeText(context, context.getString(R.string.maxhz_overlay_permission_toast), Toast.LENGTH_LONG).show()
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
                        title = stringResource(R.string.maxhz_outdoor_title),
                        subtitle = stringResource(R.string.maxhz_outdoor_subtitle),
                        checked = outdoorMode,
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_outdoor_on_toast else R.string.maxhz_outdoor_off_toast),
                                onSuccess = { outdoorMode = checked }
                            ) { MaxHzController.setOutdoorMode(checked) }
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_battery_24),
                        iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        title = stringResource(R.string.maxhz_battery_info_title),
                        subtitle = stringResource(R.string.maxhz_battery_info_subtitle),
                        badgeText = stringResource(R.string.maxhz_badge_live_read),
                        enabled = !busy,
                        groupExpanded = hwExpanded,
                        onClick = {
                            scope.launch {
                                busy = true
                                val report = withContext(Dispatchers.IO) {
                                    val p = runCatching { MaxHzController.readBatteryProtectionStatus() }.getOrNull()
                                    val pt = runCatching { MaxHzController.readPassThroughStatus() }.getOrNull()
                                    buildString {
                                        append(context.getString(R.string.maxhz_battery_section_health) + "\n")
                                        append(p?.out?.ifBlank { p.err }?.trim() ?: context.getString(R.string.maxhz_read_failed_shizuku))
                                        append("\n\n" + context.getString(R.string.maxhz_battery_section_bypass) + "\n")
                                        append(pt?.out?.ifBlank { pt.err }?.trim() ?: context.getString(R.string.maxhz_read_failed))
                                    }
                                }
                                busy = false
                                infoDialogTitle = context.getString(R.string.maxhz_battery_info_title)
                                infoDialogText = report
                            }
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_cpu_24),
                        iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFF54A45),
                        title = stringResource(R.string.maxhz_aot_title),
                        subtitle = stringResource(R.string.maxhz_aot_subtitle),
                        badgeText = if (aotState.isRunning) stringResource(R.string.maxhz_aot_badge_running, aotState.currentStep, aotState.total) else null,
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
                                text = stringResource(R.string.common_cancel),
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                onClick = { AotCompileService.cancel(context) }
                            )
                        }
                        Text(
                            text = stringResource(R.string.maxhz_aot_status_line, aotState.currentLabel, aotState.totalElapsedSec),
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
                    text = stringResource(R.string.maxhz_group_background_sleep),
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
                        title = stringResource(R.string.maxhz_freezer_title),
                        subtitle = stringResource(R.string.maxhz_freezer_subtitle),
                        checked = tombstoneEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_freezer_on_toast else R.string.maxhz_freezer_off_toast),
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
                        title = stringResource(R.string.maxhz_quick_doze_title),
                        subtitle = if (quickDozeNoMaint) stringResource(R.string.maxhz_quick_doze_sub_nomaint)
                        else stringResource(R.string.maxhz_quick_doze_sub_interval, quickDozeMinutes),
                        badgeText = stringResource(R.string.maxhz_badge_tune),
                        checked = quickDozeEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_quick_doze_on_toast else R.string.maxhz_quick_doze_off_toast),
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
                        title = stringResource(R.string.maxhz_autostart_title),
                        subtitle = stringResource(R.string.maxhz_autostart_subtitle),
                        checked = autostartLimitEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_autostart_on_toast else R.string.maxhz_autostart_off_toast),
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
                        title = stringResource(R.string.maxhz_location_title),
                        subtitle = stringResource(R.string.maxhz_location_subtitle),
                        checked = locationThrottleEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_location_on_toast else R.string.maxhz_location_off_toast),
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
                        title = stringResource(R.string.maxhz_scan_title),
                        subtitle = stringResource(R.string.maxhz_scan_subtitle),
                        checked = scanGuardEnabled,
                        enabled = !busy,
                        groupExpanded = bgExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_scan_on_toast else R.string.maxhz_scan_off_toast),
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
                    text = stringResource(R.string.maxhz_group_maintenance),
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
                        title = stringResource(R.string.maxhz_multiwindow_title),
                        subtitle = stringResource(R.string.maxhz_multiwindow_subtitle),
                        checked = forceResizable,
                        enabled = !busy,
                        groupExpanded = actionsExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_multiwindow_on_toast else R.string.maxhz_multiwindow_off_toast),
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
                        title = stringResource(R.string.maxhz_night_guard_title, nightWakeupPackages.size),
                        subtitle = stringResource(R.string.maxhz_night_guard_subtitle),
                        badgeText = stringResource(R.string.maxhz_badge_scan),
                        checked = nightWakeupEnabled,
                        enabled = !busy,
                        groupExpanded = actionsExpanded,
                        onCheckedChange = { checked ->
                            runAction(
                                successMsg = context.getString(if (checked) R.string.maxhz_night_guard_on_toast else R.string.maxhz_night_guard_off_toast),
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
                        title = stringResource(R.string.maxhz_geek_lab_title),
                        subtitle = stringResource(R.string.maxhz_geek_lab_subtitle),
                        groupExpanded = actionsExpanded,
                        onClick = { showGeekLabDialog = true }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_restore_24),
                        iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFF54A45),
                        title = stringResource(R.string.maxhz_restore_all_title),
                        subtitle = stringResource(R.string.maxhz_restore_all_subtitle),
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
            title = stringResource(R.string.maxhz_charge_dialog_title),
            summary = stringResource(R.string.maxhz_charge_dialog_summary),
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
                label = { Text(stringResource(R.string.maxhz_charge_stop_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = rechargeText,
                onValueChange = { rechargeText = it.filter(Char::isDigit).take(3) },
                label = { Text(stringResource(R.string.maxhz_charge_resume_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = stringResource(R.string.common_cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showBatteryLimitDialog = false }
                )
                GlassPillButton(
                    text = stringResource(R.string.maxhz_save_and_apply),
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
                            runAction(context.getString(R.string.maxhz_charge_updated_toast, l, r)) {
                                MaxHzController.applyBatteryProtection(l, r)
                            }
                        } else {
                            Toast.makeText(context, context.getString(R.string.maxhz_charge_saved_toast, l, r), Toast.LENGTH_SHORT).show()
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
            title = stringResource(R.string.maxhz_quick_doze_title),
            summary = stringResource(R.string.maxhz_doze_dialog_summary),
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
                        Text(stringResource(R.string.maxhz_doze_nomaint_title), fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurface)
                        Text(
                            stringResource(R.string.maxhz_doze_nomaint_sub),
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Switch(checked = draftNoMaint, onCheckedChange = { draftNoMaint = it })
                }
                if (!draftNoMaint) {
                    Text(stringResource(R.string.maxhz_doze_interval_label, draftMinutes.roundToInt()), fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
                    Slider(
                        value = draftMinutes,
                        onValueChange = { draftMinutes = it },
                        valueRange = 10f..120f,
                        steps = 10
                    )
                }
                GlassPillButton(
                    text = stringResource(R.string.maxhz_doze_query_btn),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching { MaxHzController.readQuickDozeStatus() }.getOrNull()
                            }
                            statusText = res?.out?.ifBlank { res.err }?.trim() ?: context.getString(R.string.maxhz_doze_read_failed)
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
                    text = stringResource(R.string.common_close),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showQuickDozeDialog = false }
                )
                GlassPillButton(
                    text = stringResource(R.string.maxhz_save_and_apply),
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
                            runAction(context.getString(R.string.maxhz_doze_applied_toast)) { MaxHzController.applyQuickDoze(mins, draftNoMaint) }
                        } else {
                            Toast.makeText(context, context.getString(R.string.maxhz_doze_saved_toast), Toast.LENGTH_SHORT).show()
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
            title = stringResource(R.string.maxhz_aot_title),
            summary = stringResource(R.string.maxhz_aot_dialog_summary),
            onDismissRequest = { showAotDialog = false }
        ) {
            GlassPillButton(
                text = stringResource(R.string.maxhz_aot_system_btn),
                isDark = effectiveDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    runAction(context.getString(R.string.maxhz_aot_system_toast)) { MaxHzController.applyMDexopt() }
                }
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_aot_selected_btn),
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    showAotAppPickerDialog = true
                }
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_aot_all_user_btn),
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
                            Toast.makeText(context, context.getString(R.string.maxhz_aot_no_user_apps), Toast.LENGTH_SHORT).show()
                        } else {
                            AotCompileService.start(context, context.getString(R.string.maxhz_aot_all_user_job), "speed-profile", apps)
                            Toast.makeText(context, context.getString(R.string.maxhz_aot_started_toast, apps.size), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_trim_cache_btn),
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    runAction(context.getString(R.string.maxhz_trim_cache_toast)) { MaxHzController.applyMQuickTrim() }
                }
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_aot_reset_btn),
                isDark = effectiveDark,
                style = GlassButtonStyle.Danger,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showAotDialog = false
                    runAction(context.getString(R.string.maxhz_aot_reset_toast)) { MaxHzController.restoreMDexopt() }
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
            title = stringResource(R.string.maxhz_geek_lab_title),
            summary = stringResource(R.string.maxhz_geek_dialog_summary),
            onDismissRequest = { showGeekLabDialog = false }
        ) {
            GlassPillButton(
                text = stringResource(R.string.maxhz_geek_unlock_restricted_btn),
                isDark = effectiveDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showGeekLabDialog = false
                    runAction(context.getString(R.string.maxhz_geek_unlock_restricted_toast)) {
                        MaxHzController.grantSupportPermissions()
                    }
                }
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_geek_doze_whitelist_btn),
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showGeekLabDialog = false
                    showDozeWhitelistDialog = true
                }
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_trim_cache_btn),
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    showGeekLabDialog = false
                    runAction(context.getString(R.string.maxhz_trim_cache_toast)) { MaxHzController.applyMQuickTrim() }
                }
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_geek_snapshot_btn),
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
                        infoDialogTitle = context.getString(R.string.maxhz_geek_snapshot_title)
                        infoDialogText = status?.out?.ifBlank { status.err }?.trim() ?: context.getString(R.string.maxhz_read_failed_shizuku)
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
            title = stringResource(R.string.maxhz_restore_confirm_title),
            summary = stringResource(R.string.maxhz_restore_confirm_summary),
            onDismissRequest = { showRestoreConfirmDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = stringResource(R.string.common_cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { showRestoreConfirmDialog = false }
                )
                GlassPillButton(
                    text = stringResource(R.string.maxhz_restore_confirm_btn),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Danger,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showRestoreConfirmDialog = false
                        val allNightPkgs = (nightWakeupPackages + MaxHzPrefs.nightWakeupGuardAppliedPackages(context)).distinct()
                        runAction(
                            successMsg = context.getString(R.string.maxhz_restore_done_toast),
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
                text = stringResource(R.string.common_ok),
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
        title = stringResource(R.string.maxhz_game_cfg_title),
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.maxhz_game_cfg_profile_label), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    MaxHzPrefs.GAME_PROFILE_PERFORMANCE to stringResource(R.string.maxhz_mode_game),
                    MaxHzPrefs.GAME_PROFILE_SAVER to stringResource(R.string.maxhz_mode_saver),
                    MaxHzPrefs.GAME_PROFILE_DEFAULT to stringResource(R.string.maxhz_mode_default)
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
                Text(stringResource(R.string.maxhz_game_cfg_bypass), fontSize = 13.5.sp, color = MiuixTheme.colorScheme.onSurface)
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
                Text(stringResource(R.string.maxhz_game_cfg_thermal), fontSize = 13.5.sp, color = MiuixTheme.colorScheme.onSurface)
                Switch(
                    checked = thermal,
                    onCheckedChange = {
                        thermal = it
                        MaxHzPrefs.setGameAutoThermalRelaxed(context, it)
                    }
                )
            }

            Text(stringResource(R.string.maxhz_game_cfg_exit_delay), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30, 60, 120).forEach { sec ->
                    FilterChip(
                        selected = delaySec == sec,
                        onClick = {
                            delaySec = sec
                            MaxHzPrefs.setGameAutoPerformanceExitDelaySeconds(context, sec)
                        },
                        label = { Text(stringResource(R.string.maxhz_seconds_short, sec)) }
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.maxhz_game_cfg_list_label, pkgSet.size), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                GlassPillButton(
                    text = stringResource(R.string.maxhz_pick_installed_apps),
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
                    placeholder = { Text(stringResource(R.string.maxhz_manual_pkg_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassPillButton(
                    text = stringResource(R.string.common_add),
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
                    stringResource(R.string.maxhz_game_cfg_empty),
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
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.common_remove))
                        }
                    }
                }
            }
        }
        GlassPillButton(
            text = stringResource(R.string.common_done),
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
            title = stringResource(R.string.maxhz_pick_games_title),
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
        title = stringResource(R.string.maxhz_night_dialog_title),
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
                    text = stringResource(if (scanning) R.string.maxhz_night_scanning else R.string.maxhz_night_scan_btn),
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
                            scanOutput = res?.out?.ifBlank { res.err }?.trim() ?: context.getString(R.string.maxhz_night_scan_failed)
                        }
                    }
                )
                GlassPillButton(
                    text = stringResource(R.string.maxhz_manage_list_btn),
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

            Text(stringResource(R.string.maxhz_night_list_label, guardPackages.size), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            if (guardPackages.isEmpty()) {
                Text(stringResource(R.string.maxhz_night_list_empty), fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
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
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.common_remove))
                        }
                    }
                }
            }
        }
        GlassPillButton(
            text = stringResource(R.string.common_done),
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
            title = stringResource(R.string.maxhz_pick_night_apps_title),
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
    var showSystem by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }

    // 默认仅处理用户应用；勾选「显示系统应用」后才加载并解析系统包名称
    LaunchedEffect(showSystem) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            InstalledPackages.all(context, 0)
                .filter { pi ->
                    showSystem || (((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) == 0)
                }
                .map { it.packageName to appLabel(pm, it) }
                .sortedBy { it.second.lowercase() }
        }
    }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
    }

    CenteredAppDialog(
        show = true,
        title = stringResource(R.string.maxhz_aot_picker_title, selected.size),
        onDismissRequest = onDismiss
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == "speed-profile",
                onClick = { mode = "speed-profile" },
                label = { Text(stringResource(R.string.maxhz_aot_mode_profile)) }
            )
            FilterChip(
                selected = mode == "speed",
                onClick = { mode = "speed" },
                label = { Text(stringResource(R.string.maxhz_aot_mode_speed)) }
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.maxhz_search_app_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.apps_show_system_title), fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
            Switch(checked = showSystem, onCheckedChange = { showSystem = it })
        }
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
                text = stringResource(R.string.common_cancel),
                isDark = isDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.weight(1f),
                onClick = onDismiss
            )
            GlassPillButton(
                text = stringResource(R.string.maxhz_aot_start_btn),
                isDark = isDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                enabled = selected.isNotEmpty(),
                modifier = Modifier.weight(1f),
                onClick = {
                    val chosen = apps.filter { it.first in selected }
                    AotCompileService.start(context, context.getString(R.string.maxhz_aot_picker_job), mode, chosen)
                    Toast.makeText(context, context.getString(R.string.maxhz_aot_picker_started_toast, chosen.size), Toast.LENGTH_SHORT).show()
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
        title = stringResource(R.string.maxhz_doze_wl_title, whitelist.size),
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
                placeholder = { Text(stringResource(R.string.maxhz_doze_wl_hint)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            GlassPillButton(
                text = stringResource(R.string.common_add),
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
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.common_remove))
                        }
                    }
                }
            }
        }
        GlassPillButton(
            text = stringResource(R.string.common_close),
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
    var showSystem by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selected by remember { mutableStateOf(initialSelected) }

    LaunchedEffect(showSystem) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            InstalledPackages.all(context, 0)
                .filter { pi ->
                    showSystem ||
                        (((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) == 0) ||
                        pi.packageName in initialSelected
                }
                .map { it.packageName to appLabel(pm, it) }
                .sortedWith(compareByDescending<Pair<String, String>> { it.first in initialSelected }.thenBy { it.second.lowercase() })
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
            placeholder = { Text(stringResource(R.string.maxhz_search_app_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.apps_show_system_title), fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
            Switch(checked = showSystem, onCheckedChange = { showSystem = it })
        }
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
                text = stringResource(R.string.common_cancel),
                isDark = isDark,
                style = GlassButtonStyle.Regular,
                modifier = Modifier.weight(1f),
                onClick = onDismiss
            )
            GlassPillButton(
                text = stringResource(R.string.common_ok),
                isDark = isDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.weight(1f),
                onClick = { onConfirm(selected) }
            )
        }
    }
}
