package moe.shizuku.manager.settings

import android.content.ComponentName
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontFamily
import moe.shizuku.manager.adb.LocalNetworkGate
import moe.shizuku.manager.utils.StartupCoordinator
import rikka.core.util.ClipboardUtils
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.app.ThemeHelper
import moe.shizuku.manager.home.GroupHeaderWithToggle
import moe.shizuku.manager.home.MiuixRowIcon
import moe.shizuku.manager.home.MiuixSubPageTopBar
import moe.shizuku.manager.home.onLongPressToggle
import moe.shizuku.manager.ktx.isComponentEnabled
import moe.shizuku.manager.ktx.setComponentEnabled
import moe.shizuku.manager.receiver.BootCompleteReceiver
import moe.shizuku.manager.service.WatchdogService
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.RootBootScriptHelper
import rikka.material.app.LocaleDelegate
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import android.widget.Toast
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import moe.shizuku.manager.home.CenteredAppDialog
import moe.shizuku.manager.maxhz.BackdropProvider
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassCard
import moe.shizuku.manager.maxhz.GlassLight
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.maxhz.GlassThemeState
import moe.shizuku.manager.maxhz.MaxHzComposeRefreshBus
import moe.shizuku.manager.maxhz.TitaniumDark
import moe.shizuku.manager.maxhz.getSystemOrAppPrimaryColor
import moe.shizuku.manager.maxhz.glassBackgroundBrush
import moe.shizuku.manager.update.AppUpdateDialog
import moe.shizuku.manager.update.AppUpdater
import java.util.Locale

@Composable
fun SettingsGlassScreen(
    isDark: Boolean,
    isBlackNightTheme: Boolean,
    primaryColor: Color = if (isDark) Color(0xFF10B981) else Color(0xFF059669),
    onBackClick: () -> Unit,
    onRecreate: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val effectiveDark = isDark || isBlackNightTheme
    val activePrimaryColor = getSystemOrAppPrimaryColor(effectiveDark)
    val bgBrush = glassBackgroundBrush(isDark = isDark, isBlackNightTheme = isBlackNightTheme)

    val bootComponent = remember { ComponentName(context.packageName, BootCompleteReceiver::class.java.name) }
    LaunchedEffect(bootComponent) {
        if (!context.packageManager.isComponentEnabled(bootComponent)) {
            context.packageManager.setComponentEnabled(bootComponent, true)
        }
    }
    var startOnBoot by remember { mutableStateOf(ShizukuSettings.isKeepStartOnBoot()) }
    var watchdog by remember { mutableStateOf(ShizukuSettings.getWatchdog()) }
    var showForegroundNotification by remember { mutableStateOf(ShizukuSettings.getShowForegroundNotification()) }
    var tcpMode by remember { mutableStateOf(ShizukuSettings.getTcpMode()) }
    var tcpPort by remember { mutableIntStateOf(ShizukuSettings.getTcpPort()) }
    var nightMode by remember { mutableIntStateOf(ShizukuSettings.getNightMode()) }
    var blackNightTheme by remember { mutableStateOf(ThemeHelper.isBlackNightTheme(context)) }
    var useSystemColor by remember { mutableStateOf(ThemeHelper.isUsingSystemColor()) }
    var autoCheckUpdate by remember { mutableStateOf(AppUpdater.isAutoCheckEnabled()) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var pendingReleaseInfo by remember { mutableStateOf<AppUpdater.ReleaseInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    var showPortDialog by remember { mutableStateOf(false) }
    var showNightModeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showConnectionDiagDialog by remember { mutableStateOf(false) }
    val coordinatorSnap by StartupCoordinator.state.collectAsState()

    var startupExpanded by remember { mutableStateOf(false) }
    var appearanceExpanded by remember { mutableStateOf(false) }
    var languageExpanded by remember { mutableStateOf(false) }
    var aboutExpanded by remember { mutableStateOf(false) }

    BackdropProvider(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(),
                contentPadding = PaddingValues(
                    top = 54.dp,
                    start = 14.dp,
                    end = 14.dp,
                    bottom = 48.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Miuix 顶栏标头（支持长按展开说明）
                item(key = "header-top") {
                    MiuixSubPageTopBar(
                        title = stringResource(R.string.settings_title),
                        subtitle = "管理开机自启、服务进程守护、界面深浅色外观与多语言偏好",
                        isDark = effectiveDark,
                        primaryColor = activePrimaryColor,
                        onBackClick = onBackClick
                    )
                }

                // 1. 启动与常驻
                item(key = "section-startup") {
                    Column {
                        GroupHeaderWithToggle(
                            text = stringResource(R.string.settings_section_startup),
                            isDark = effectiveDark,
                            primaryColor = activePrimaryColor,
                            expanded = startupExpanded,
                            onToggle = { startupExpanded = !startupExpanded }
                        )
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            isDark = effectiveDark,
                            isBlackNightTheme = isBlackNightTheme,
                            cornerRadius = 20.dp
                        ) {
                        SettingsMiuixSwitchRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_root_24dp),
                            iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFDC2626),
                            title = stringResource(R.string.settings_start_on_boot),
                            subtitle = stringResource(R.string.settings_start_on_boot_summary),
                            checked = startOnBoot,
                            groupExpanded = startupExpanded,
                            onCheckedChange = { checked ->
                                if (!context.packageManager.isComponentEnabled(bootComponent)) {
                                    context.packageManager.setComponentEnabled(bootComponent, true)
                                }
                                ShizukuSettings.getPreferences().edit().putBoolean(ShizukuSettings.KEEP_START_ON_BOOT, checked).apply()
                                startOnBoot = checked
                                if (checked) {
                                    val currentMode = ShizukuSettings.getLastLaunchMode()
                                    if (currentMode == ShizukuSettings.LaunchMethod.ROOT ||
                                        (currentMode == ShizukuSettings.LaunchMethod.UNKNOWN && EnvironmentUtils.isRooted())
                                    ) {
                                        if (currentMode == ShizukuSettings.LaunchMethod.UNKNOWN) {
                                            ShizukuSettings.setLastLaunchMode(ShizukuSettings.LaunchMethod.ROOT)
                                        }
                                        RootBootScriptHelper.installBootScript()
                                    }
                                } else {
                                    RootBootScriptHelper.removeBootScript()
                                }
                            }
                        )
                        SettingsMiuixSwitchRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_shield_24),
                            iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                            title = stringResource(R.string.settings_watchdog),
                            subtitle = stringResource(R.string.settings_watchdog_summary),
                            checked = watchdog,
                            groupExpanded = startupExpanded,
                            onCheckedChange = { checked ->
                                ShizukuSettings.setWatchdog(context, checked)
                                watchdog = ShizukuSettings.getWatchdog()
                            }
                        )
                        SettingsMiuixSwitchRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_system_icon),
                            iconTint = if (effectiveDark) Color(0xFF818CF8) else Color(0xFF4F46E5),
                            title = "显示后台常驻通知",
                            subtitle = "在系统通知栏常驻显示后台守护通知。默认关闭，保持状态栏纯净无图标。",
                            checked = showForegroundNotification,
                            groupExpanded = startupExpanded,
                            onCheckedChange = { checked ->
                                ShizukuSettings.setShowForegroundNotification(context, checked)
                                moe.shizuku.manager.maxhz.MaxHzPrefs.setShowForegroundNotification(context, checked)
                                showForegroundNotification = checked
                                if (watchdog) {
                                    WatchdogService.start(context)
                                }
                            }
                        )
                        SettingsMiuixSwitchRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_wadb_24),
                            iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                            title = stringResource(R.string.settings_tcp_mode),
                            subtitle = stringResource(R.string.settings_tcp_mode_summary),
                            checked = tcpMode,
                            groupExpanded = startupExpanded,
                            onCheckedChange = { checked ->
                                ShizukuSettings.setTcpMode(checked)
                                tcpMode = ShizukuSettings.getTcpMode()
                            }
                        )
                        SettingsMiuixActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_terminal_24),
                            iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                            title = stringResource(R.string.settings_tcp_port),
                            subtitle = "设置在启用 TCP 端口监听时使用的固定本地端口号（默认 5555）",
                            valueText = "$tcpPort",
                            groupExpanded = startupExpanded,
                            onClick = { showPortDialog = true }
                        )
                    }
                }
            }

            // 2. 界面外观与主题
            item(key = "section-appearance") {
                Column {
                    GroupHeaderWithToggle(
                        text = stringResource(R.string.settings_section_appearance),
                        isDark = effectiveDark,
                        primaryColor = activePrimaryColor,
                        expanded = appearanceExpanded,
                        onToggle = { appearanceExpanded = !appearanceExpanded }
                    )
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        isDark = effectiveDark,
                        isBlackNightTheme = isBlackNightTheme,
                        cornerRadius = 20.dp
                    ) {
                        val nightModeSummary = when (nightMode) {
                            AppCompatDelegate.MODE_NIGHT_NO -> stringResource(R.string.settings_night_mode_off)
                            AppCompatDelegate.MODE_NIGHT_YES -> stringResource(R.string.settings_night_mode_on)
                            else -> stringResource(R.string.settings_night_mode_follow_system)
                        }
                        SettingsMiuixActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_outline_dark_mode_24),
                            iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                            title = stringResource(R.string.dark_theme),
                            subtitle = "切换应用界面的浅色、深色或跟随系统深色模式策略",
                            valueText = nightModeSummary,
                            groupExpanded = appearanceExpanded,
                            onClick = { showNightModeDialog = true }
                        )
                        if (nightMode != AppCompatDelegate.MODE_NIGHT_NO) {
                            SettingsMiuixSwitchRow(
                                isDark = effectiveDark,
                                icon = painterResource(R.drawable.ic_maxhz_sun_24),
                                iconTint = if (effectiveDark) Color(0xFF818CF8) else Color(0xFF4F46E5),
                                title = stringResource(R.string.settings_black_night_theme),
                                subtitle = stringResource(R.string.settings_black_night_theme_summary),
                                checked = blackNightTheme,
                                groupExpanded = appearanceExpanded,
                                onCheckedChange = { checked ->
                                    ShizukuSettings.getPreferences().edit().putBoolean(ThemeHelper.KEY_BLACK_NIGHT_THEME, checked).apply()
                                    blackNightTheme = checked
                                    GlassThemeState.sync()
                                    MaxHzComposeRefreshBus.bump()
                                }
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SettingsMiuixSwitchRow(
                                isDark = effectiveDark,
                                icon = painterResource(R.drawable.ic_system_icon),
                                iconTint = activePrimaryColor,
                                title = stringResource(R.string.settings_use_system_color),
                                subtitle = "提取系统壁纸主色调（Material You）作为界面动态强调色",
                                checked = useSystemColor,
                                groupExpanded = appearanceExpanded,
                                onCheckedChange = { checked ->
                                    ShizukuSettings.getPreferences().edit().putBoolean(ThemeHelper.KEY_USE_SYSTEM_COLOR, checked).apply()
                                    useSystemColor = checked
                                    GlassThemeState.sync()
                                    MaxHzComposeRefreshBus.bump()
                                }
                            )
                        }
                    }
                }
            }

            // 3. 语言与国际化
            item(key = "section-language") {
                Column {
                    GroupHeaderWithToggle(
                        text = stringResource(R.string.settings_section_language),
                        isDark = effectiveDark,
                        primaryColor = activePrimaryColor,
                        expanded = languageExpanded,
                        onToggle = { languageExpanded = !languageExpanded }
                    )
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        isDark = effectiveDark,
                        isBlackNightTheme = isBlackNightTheme,
                        cornerRadius = 20.dp
                    ) {
                        val currentConfiguredLang = ShizukuSettings.getPreferences().getString(ShizukuSettings.LANGUAGE, "SYSTEM") ?: "SYSTEM"
                        val currentLangName = if (currentConfiguredLang == "SYSTEM" || currentConfiguredLang.isEmpty()) {
                            stringResource(R.string.follow_system)
                        } else {
                            when (currentConfiguredLang) {
                                "zh-CN" -> "简体中文"
                                "zh-TW" -> "繁體中文"
                                "en" -> "English"
                                else -> {
                                    val currentLocale = ShizukuSettings.getLocale()
                                    currentLocale?.getDisplayName(currentLocale)?.replaceFirstChar { it.uppercase() } ?: stringResource(R.string.follow_system)
                                }
                            }
                        }
                        SettingsMiuixActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_outline_translate_24),
                            iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                            title = stringResource(R.string.settings_language),
                            subtitle = "单独指定本应用界面的显示语言，无需更改系统全局语言",
                            valueText = currentLangName,
                            groupExpanded = languageExpanded,
                            onClick = { showLanguageDialog = true }
                        )
                    }
                }
            }

            // 4. 关于与更新
            item(key = "section-about") {
                Column {
                    GroupHeaderWithToggle(
                        text = stringResource(R.string.settings_section_about),
                        isDark = effectiveDark,
                        primaryColor = activePrimaryColor,
                        expanded = aboutExpanded,
                        onToggle = { aboutExpanded = !aboutExpanded }
                    )
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        isDark = effectiveDark,
                        isBlackNightTheme = isBlackNightTheme,
                        cornerRadius = 20.dp
                    ) {
                        val updateValueText = when {
                            isCheckingUpdate -> "检查中..."
                            pendingReleaseInfo != null -> "发现 v${pendingReleaseInfo!!.versionName}"
                            else -> "v${AppUpdater.getCurrentVersionName()}"
                        }
                        SettingsMiuixActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_system_icon),
                            iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                            title = "检查更新",
                            subtitle = "连接 GitHub Releases 检测新版本，支持应用内一键下载与特权静默安装",
                            valueText = updateValueText,
                            groupExpanded = aboutExpanded,
                            onClick = {
                                if (isCheckingUpdate) return@SettingsMiuixActionRow
                                if (pendingReleaseInfo != null) {
                                    showUpdateDialog = true
                                    return@SettingsMiuixActionRow
                                }
                                isCheckingUpdate = true
                                scope.launch {
                                    val result = AppUpdater.checkForUpdate()
                                    isCheckingUpdate = false
                                    result.onSuccess { info ->
                                        AppUpdater.markAutoCheckPerformed()
                                        if (info != null) {
                                            pendingReleaseInfo = info
                                            showUpdateDialog = true
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "当前已是最新版本 (v${AppUpdater.getCurrentVersionName()})",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "检查更新失败，请检查网络连接",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                        SettingsMiuixSwitchRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_shield_24),
                            iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                            title = "启动时自动检查更新",
                            subtitle = "打开应用主页时后台静默检测 GitHub 新版本并弹窗提醒",
                            checked = autoCheckUpdate,
                            groupExpanded = aboutExpanded,
                            onCheckedChange = { checked ->
                                AppUpdater.setAutoCheckEnabled(checked)
                                autoCheckUpdate = checked
                            }
                        )
                        SettingsMiuixActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_terminal_24),
                            iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                            title = "系统环境与连接诊断",
                            subtitle = "查看本地网络权限 (LNP)、实际连接 host:port、端口探测、状态机与重连计数，支持复制日志",
                            valueText = coordinatorSnap.phase.label,
                            groupExpanded = aboutExpanded,
                            onClick = { showConnectionDiagDialog = true }
                        )
                        SettingsMiuixActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_baseline_link_24),
                            iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                            title = "GitHub 开源仓库",
                            subtitle = "访问 WEIHEWU/shizuku-sam 查看源码、更新日志或手动下载历史构建",
                            groupExpanded = aboutExpanded,
                            onClick = {
                                CustomTabsHelper.launchUrlOrCopy(context, AppUpdater.RELEASES_PAGE_URL)
                            }
                        )
                        SettingsMiuixActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_baseline_link_24),
                            iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                            title = stringResource(R.string.settings_translation),
                            subtitle = stringResource(R.string.settings_translation_summary, stringResource(R.string.app_name)),
                            groupExpanded = aboutExpanded,
                            onClick = {
                                CustomTabsHelper.launchUrlOrCopy(context, context.getString(R.string.translation_url))
                            }
                        )
                    }
                }
            }


        }
    }
    }
}

    if (showUpdateDialog && pendingReleaseInfo != null) {
        AppUpdateDialog(
            releaseInfo = pendingReleaseInfo,
            isDark = effectiveDark,
            primaryColor = activePrimaryColor,
            onDismiss = { showUpdateDialog = false }
        )
    }

    // Miuix 窗口级弹窗：端口修改
    var inputPort by remember(showPortDialog, tcpPort) { mutableStateOf(tcpPort.toString()) }
    var portDialogShowDesc by remember(showPortDialog) { mutableStateOf(false) }
    CenteredAppDialog(
        show = showPortDialog,
        title = stringResource(R.string.settings_port_dialog_title),
        summary = if (portDialogShowDesc) "请输入 1 ~ 65535 之间的合法本地 TCP 端口号（建议保持默认 5555）。" else null,
        onDismissRequest = { showPortDialog = false }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onLongPressToggle(haptic) { portDialogShowDesc = !portDialogShowDesc },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextField(
                value = inputPort,
                onValueChange = { inputPort = it.filter { ch -> ch.isDigit() }.take(5) },
                label = "端口号 (1 - 65535)",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    onClick = { showPortDialog = false },
                    modifier = Modifier.weight(1f)
                )
                GlassPillButton(
                    text = stringResource(android.R.string.ok),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(activePrimaryColor),
                    onClick = {
                        val port = inputPort.toIntOrNull()
                        if (port != null && port in 1..65535) {
                            ShizukuSettings.setTcpPort(port)
                            tcpPort = port
                        }
                        showPortDialog = false
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Miuix 窗口级弹窗：深色模式选择
    val nightOptions = listOf(
        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to stringResource(R.string.settings_night_mode_follow_system),
        AppCompatDelegate.MODE_NIGHT_YES to stringResource(R.string.settings_night_mode_on),
        AppCompatDelegate.MODE_NIGHT_NO to stringResource(R.string.settings_night_mode_off)
    )
    CenteredAppDialog(
        show = showNightModeDialog,
        title = stringResource(R.string.settings_night_mode_title),
        onDismissRequest = { showNightModeDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            nightOptions.forEach { (mode, label) ->
                val selected = nightMode == mode
                val itemBg = when {
                    selected && effectiveDark -> activePrimaryColor.copy(alpha = 0.24f)
                    selected && !effectiveDark -> activePrimaryColor.copy(alpha = 0.14f)
                    effectiveDark -> Color(0x22FFFFFF)
                    else -> Color(0x73FFFFFF)
                }
                val itemBorder = when {
                    selected && effectiveDark -> activePrimaryColor.copy(alpha = 0.48f)
                    selected && !effectiveDark -> activePrimaryColor.copy(alpha = 0.32f)
                    effectiveDark -> TitaniumDark.Hairline
                    else -> GlassLight.Hairline
                }
                val itemFg = if (selected) activePrimaryColor else MiuixTheme.colorScheme.onSurface
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(itemBg)
                        .border(1.dp, itemBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (nightMode != mode) {
                                ShizukuSettings.getPreferences().edit().putInt(ShizukuSettings.NIGHT_MODE, mode).apply()
                                nightMode = mode
                                showNightModeDialog = false
                                GlassThemeState.sync()
                                MaxHzComposeRefreshBus.bump()
                            } else {
                                showNightModeDialog = false
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = itemFg
                    )
                    if (selected) {
                        Text(
                            text = "✓",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = itemFg
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            GlassPillButton(
                text = stringResource(android.R.string.cancel),
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                onClick = { showNightModeDialog = false },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Miuix 窗口级弹窗：语言选择
    val locales = listOf(
        "SYSTEM" to stringResource(R.string.follow_system),
        "zh-CN" to "简体中文",
        "zh-TW" to "繁體中文",
        "en" to "English"
    )
    val prefTag = ShizukuSettings.getPreferences().getString(ShizukuSettings.LANGUAGE, "SYSTEM")
    val currentConfiguredLang = if (prefTag.isNullOrEmpty()) "SYSTEM" else prefTag

    CenteredAppDialog(
        show = showLanguageDialog,
        title = stringResource(R.string.settings_section_language),
        onDismissRequest = { showLanguageDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            locales.forEach { (tag, label) ->
                val selected = currentConfiguredLang == tag
                val itemBg = when {
                    selected && effectiveDark -> activePrimaryColor.copy(alpha = 0.24f)
                    selected && !effectiveDark -> activePrimaryColor.copy(alpha = 0.14f)
                    effectiveDark -> Color(0x22FFFFFF)
                    else -> Color(0x73FFFFFF)
                }
                val itemBorder = when {
                    selected && effectiveDark -> activePrimaryColor.copy(alpha = 0.48f)
                    selected && !effectiveDark -> activePrimaryColor.copy(alpha = 0.32f)
                    effectiveDark -> TitaniumDark.Hairline
                    else -> GlassLight.Hairline
                }
                val itemFg = if (selected) activePrimaryColor else MiuixTheme.colorScheme.onSurface
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(itemBg)
                        .border(1.dp, itemBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val locale = if ("SYSTEM" == tag) {
                                LocaleDelegate.systemLocale
                            } else {
                                Locale.forLanguageTag(tag)
                            }
                            LocaleDelegate.defaultLocale = locale
                            ShizukuSettings.getPreferences().edit().putString(ShizukuSettings.LANGUAGE, tag).apply()
                            showLanguageDialog = false
                            onRecreate()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = itemFg
                    )
                    if (selected) {
                        Text(
                            text = "✓",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = itemFg
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            GlassPillButton(
                text = stringResource(android.R.string.cancel),
                isDark = effectiveDark,
                style = GlassButtonStyle.Regular,
                onClick = { showLanguageDialog = false },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    var diagRefreshTick by remember(showConnectionDiagDialog) { mutableIntStateOf(0) }
    val diagPermSummary = remember(showConnectionDiagDialog, diagRefreshTick, coordinatorSnap) {
        if (showConnectionDiagDialog) LocalNetworkGate.diagnosticStatusText(context) else ""
    }
    val diagReportText = remember(showConnectionDiagDialog, diagRefreshTick, coordinatorSnap) {
        if (showConnectionDiagDialog) StartupCoordinator.buildDiagnosticReport(context) else ""
    }
    CenteredAppDialog(
        show = showConnectionDiagDialog,
        title = "系统环境与连接诊断",
        summary = "权限：$diagPermSummary · 目标：${coordinatorSnap.lastConnectEndpoint}",
        onDismissRequest = { showConnectionDiagDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (effectiveDark) Color(0x38384850) else Color(0xFFF3F6FA))
                    .border(1.dp, if (effectiveDark) TitaniumDark.Hairline else GlassLight.Hairline, RoundedCornerShape(14.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = diagReportText,
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                }
            }

            if (!LocalNetworkGate.hasPermission(context)) {
                GlassPillButton(
                    text = "去系统设置开启本地网络权限",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent,
                    onClick = { LocalNetworkGate.openAppPermissionSettings(context) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassPillButton(
                    text = if (coordinatorSnap.retryStoppedByUser) "恢复自动重连" else "停止重试",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    onClick = {
                        if (coordinatorSnap.retryStoppedByUser) {
                            StartupCoordinator.resumeAutoRetry()
                            Toast.makeText(context, "已恢复自动重连", Toast.LENGTH_SHORT).show()
                        } else {
                            StartupCoordinator.stopAutoRetry(context)
                            Toast.makeText(context, "已停止后台自动重试", Toast.LENGTH_SHORT).show()
                        }
                        diagRefreshTick++
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassPillButton(
                    text = "复制日志",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(activePrimaryColor),
                    onClick = {
                        if (ClipboardUtils.put(context, diagReportText)) {
                            Toast.makeText(context, "已复制诊断报告与日志", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassPillButton(
                    text = "关闭",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    onClick = { showConnectionDiagDialog = false },
                    modifier = Modifier.weight(0.8f)
                )
            }
        }
    }
}

@Composable
private fun SettingsMiuixSwitchRow(
    isDark: Boolean,
    icon: Painter,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    groupExpanded: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var rowToggled by remember(groupExpanded) { mutableStateOf(false) }
    val showSubtitle = groupExpanded xor rowToggled

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onLongPressToggle(haptic) { rowToggled = !rowToggled }
    ) {
        SwitchPreference(
            title = title,
            summary = if (showSubtitle && subtitle.isNotBlank()) subtitle else null,
            checked = checked,
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
            onCheckedChange = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            },
            startAction = {
                MiuixRowIcon(isDark = isDark, icon = icon, iconTint = iconTint)
            }
        )
    }
}

@Composable
private fun SettingsMiuixActionRow(
    isDark: Boolean,
    icon: Painter,
    iconTint: Color,
    title: String,
    subtitle: String,
    valueText: String? = null,
    groupExpanded: Boolean = false,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var rowToggled by remember(groupExpanded) { mutableStateOf(false) }
    val showSubtitle = groupExpanded xor rowToggled

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onLongPressToggle(haptic) { rowToggled = !rowToggled }
    ) {
        ArrowPreference(
            title = title,
            summary = if (showSubtitle && subtitle.isNotBlank()) subtitle else null,
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            startAction = {
                MiuixRowIcon(isDark = isDark, icon = icon, iconTint = iconTint)
            },
            endActions = {
                if (!valueText.isNullOrBlank()) {
                    Text(
                        text = valueText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions
                    )
                }
            }
        )
    }
}
