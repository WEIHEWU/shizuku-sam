package moe.shizuku.manager.ui.screen

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.materialkolor.PaletteStyle
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbRoot
import moe.shizuku.manager.adb.AdbStarter
import moe.shizuku.manager.maxhz.AdbActionRow
import moe.shizuku.manager.maxhz.CenteredAppDialog
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassCard
import moe.shizuku.manager.maxhz.GlassOutlinedTextField
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.maxhz.GroupHeaderWithToggle
import moe.shizuku.manager.maxhz.MaxHzAccessibilityService
import moe.shizuku.manager.maxhz.SectionHeader
import moe.shizuku.manager.maxhz.SwitchItemRow
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.start.AdbPortPersistence
import moe.shizuku.manager.start.PhantomProcessKiller
import moe.shizuku.manager.start.StartMethodGuard
import moe.shizuku.manager.start.applyAdbWithoutDeveloperOptions
import moe.shizuku.manager.start.canWriteSecureSettings
import moe.shizuku.manager.start.restoreDeveloperOptions
import moe.shizuku.manager.start.startMethodLabelRes
import moe.shizuku.manager.ui.component.ChoiceRow
import moe.shizuku.manager.ui.component.stripHtmlTags
import moe.shizuku.manager.ui.theme.DEFAULT_ACCENT_COLOR
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.ui.theme.ThemeState
import moe.shizuku.manager.update.AppUpdateDialog
import moe.shizuku.manager.update.AppUpdater
import moe.shizuku.manager.utils.AccessibilityHelper
import moe.shizuku.manager.utils.AppLocale
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.EnvironmentUtils
import moe.shizuku.manager.utils.SelinuxMode
import moe.shizuku.manager.utils.SettingsHelper
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.readSelinuxMode
import rikka.shizuku.manager.ShizukuLocales
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

private const val FOTA_AGENT_PACKAGE = "com.sdet.fotaagent"
private const val CUSTOM_ACCENT = "custom"

private val AccentChoices = listOf(
    DEFAULT_ACCENT_COLOR to R.string.settings_accent_green,
    "#3F51B5" to R.string.settings_accent_indigo,
    "#6750A4" to R.string.settings_accent_purple,
    "#1565C0" to R.string.settings_accent_blue,
    "#006A6A" to R.string.settings_accent_teal,
    "#8B5000" to R.string.settings_accent_orange,
    "#8E4585" to R.string.settings_accent_pink,
)

private fun normalizedAccentHex(value: String): String? {
    val digits = value.trim().removePrefix("#")
    if (digits.length != 6 || digits.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
        return null
    }
    return "#${digits.uppercase()}"
}

private val PaletteStyles = listOf(
    PaletteStyle.TonalSpot,
    PaletteStyle.Vibrant,
    PaletteStyle.Expressive,
    PaletteStyle.Monochrome,
)

@StringRes
private fun paletteLabelRes(style: PaletteStyle): Int = when (style) {
    PaletteStyle.Vibrant -> R.string.settings_palette_vibrant
    PaletteStyle.Expressive -> R.string.settings_palette_expressive
    PaletteStyle.Monochrome -> R.string.settings_palette_monochrome
    else -> R.string.settings_palette_tonal_spot
}

/**
 * Miuix + 液态玻璃风格设置页。
 *
 * 严格约束：
 * - 所有开关和启动选项 100% 直接调用 Shizuku-Next 原生 ShizukuSettings API；
 * - 绝不包含旧版“开启开机自启强改模式为 ROOT”逻辑，也绝不写入 ADB_ENABLED；
 * - 不恢复已物理删除的 Stealth / UpdateCheck / BugReport / Coffee / Contributors 入口。
 */
@Composable
fun SettingsScreen(
    bottomPadding: Dp
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val isAmoled = LocalAmoledTheme.current
    val effectiveDark = isDark || isAmoled
    val primaryColor = MaterialTheme.colorScheme.primary

    var startOnBoot by remember { mutableStateOf(ShizukuSettings.getStartOnBoot(context)) }
    var watchdog by remember { mutableStateOf(ShizukuSettings.getWatchdog()) }
    var autoDisableWireless by remember { mutableStateOf(ShizukuSettings.getAutoDisableWirelessDebugging()) }
    var fotaAgentInstalled by remember { mutableStateOf(isFotaAgentInstalled(context)) }
    var startMethod by remember { mutableStateOf(migrateStartMethodIfNeeded(context)) }
    var systemStartMethod by remember {
        mutableStateOf(
            if (fotaAgentInstalled &&
                !ShizukuSettings.getPreferences().contains(ShizukuSettings.Keys.KEY_SYSTEM_START_METHOD)
            ) {
                ShizukuSettings.setSystemStartMethod(ShizukuSettings.SYSTEM_START_EXPLOIT)
                ShizukuSettings.SYSTEM_START_EXPLOIT
            } else {
                ShizukuSettings.getSystemStartMethod()
            }
        )
    }
    val wirelessSupported = remember { StartMethodGuard.supportsWirelessDebugging() }
    var adbFallback by remember { mutableStateOf(ShizukuSettings.getAdbFallback()) }
    var waitForWifi by remember { mutableStateOf(ShizukuSettings.getWaitForWifi()) }
    var forceWireless by remember { mutableStateOf(ShizukuSettings.getForceWirelessDebugging()) }
    val forceWirelessActive = wirelessSupported && forceWireless
    var persistAdbPort by remember { mutableStateOf(ShizukuSettings.getPersistAdbPort()) }

    val selinuxPermissive by produceState(initialValue = false) {
        value = withContext(Dispatchers.IO) {
            runCatching { readSelinuxMode() }.getOrNull().let {
                it == SelinuxMode.PERMISSIVE || it == SelinuxMode.DISABLED
            }
        }
    }
    var tcpMode by remember { mutableStateOf(ShizukuSettings.getTcpMode()) }
    val classicPortFallback by produceState(initialValue = false) {
        value = withContext(Dispatchers.IO) {
            runCatching { AdbPortPersistence.needsClassicPortFallback(context) }.getOrDefault(false)
        }
    }
    LaunchedEffect(classicPortFallback, forceWireless) {
        if (classicPortFallback && forceWireless && !tcpMode) {
            ShizukuSettings.setTcpMode(true)
            tcpMode = true
        }
    }

    var tcpPort by remember { mutableStateOf(ShizukuSettings.getTcpPort().toString()) }
    var nightMode by remember { mutableStateOf(ShizukuSettings.getNightMode()) }
    var language by remember { mutableStateOf(ShizukuSettings.getLanguageTag()) }
    var useSystemColor by remember {
        mutableStateOf(ShizukuSettings.getPreferences().getBoolean(ShizukuSettings.Keys.KEY_USE_SYSTEM_COLOR, true))
    }
    var blackNight by remember {
        mutableStateOf(ShizukuSettings.getPreferences().getBoolean(ShizukuSettings.Keys.KEY_BLACK_NIGHT_THEME, false))
    }
    var accentColor by remember {
        mutableStateOf(
            normalizedAccentHex(
                ShizukuSettings.getPreferences().getString(
                    ShizukuSettings.Keys.KEY_ACCENT_COLOR,
                    DEFAULT_ACCENT_COLOR
                ) ?: DEFAULT_ACCENT_COLOR
            ) ?: DEFAULT_ACCENT_COLOR
        )
    }
    var paletteStyle by remember {
        mutableStateOf(
            runCatching {
                PaletteStyle.valueOf(
                    ShizukuSettings.getPreferences().getString(
                        ShizukuSettings.Keys.KEY_PALETTE_STYLE,
                        PaletteStyle.TonalSpot.name
                    ) ?: PaletteStyle.TonalSpot.name
                )
            }.getOrDefault(PaletteStyle.TonalSpot)
        )
    }

    var legacyPairing by remember { mutableStateOf(ShizukuSettings.getLegacyPairing()) }
    var secureQuickTiles by remember { mutableStateOf(ShizukuSettings.getSecureQuickTiles()) }
    var requireGrantAuthentication by remember { mutableStateOf(ShizukuSettings.getRequireGrantAuthentication()) }
    var adbWithoutDeveloperOptions by remember { mutableStateOf(ShizukuSettings.getAdbWithoutDeveloperOptions()) }
    var writeSecureSettings by remember { mutableStateOf(context.canWriteSecureSettings()) }
    var accessibilityBoostEnabled by remember {
        mutableStateOf(
            MaxHzAccessibilityService.isServiceAlive ||
                runCatching { MaxHzAccessibilityService.isSettingEnabled(context) }.getOrDefault(false)
        )
    }
    var phantomDisabled by remember { mutableStateOf(false) }
    var phantomUpdating by remember { mutableStateOf(false) }
    var rootAvailable by remember { mutableStateOf(false) }

    val canPersistAdbPort = remember(startMethod, fotaAgentInstalled) {
        val running = ShizukuSettings.getRunningStartMethod()
        startMethod == ShizukuSettings.StartMethod.ROOT ||
            running == ShizukuSettings.StartMethod.ROOT ||
            running == ShizukuSettings.StartMethod.SYSTEM ||
            fotaAgentInstalled
    }

    // 分组说明展开状态
    var headerExpanded by remember { mutableStateOf(false) }
    var startupExpanded by remember { mutableStateOf(false) }
    var wirelessExpanded by remember { mutableStateOf(false) }
    var toolsExpanded by remember { mutableStateOf(false) }
    var appearanceExpanded by remember { mutableStateOf(false) }
    var aboutExpanded by remember { mutableStateOf(false) }

    // 弹窗状态
    var themeDialog by remember { mutableStateOf(false) }
    var languageDialog by remember { mutableStateOf(false) }
    var accentDialog by remember { mutableStateOf(false) }
    var customAccentDialog by remember { mutableStateOf(false) }
    var customAccentDraft by remember { mutableStateOf(accentColor) }
    var paletteDialog by remember { mutableStateOf(false) }
    var startMethodDialog by remember { mutableStateOf(false) }
    var systemStartDialog by remember { mutableStateOf(false) }
    var tcpPortDialog by remember { mutableStateOf(false) }
    var closeTcpDialog by remember { mutableStateOf(false) }
    var restartAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var restartWifiNote by remember { mutableStateOf(false) }
    var batteryPrompt by remember { mutableStateOf<(() -> Unit)?>(null) }
    var adbWithoutDeveloperOptionsPrompt by remember { mutableStateOf(false) }
    var autoCheckUpdate by remember { mutableStateOf(AppUpdater.isAutoCheckEnabled()) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<AppUpdater.ReleaseInfo?>(null) }

    fun setAccentColor(value: String) {
        ShizukuSettings.getPreferences().edit()
            .putString(ShizukuSettings.Keys.KEY_ACCENT_COLOR, value).apply()
        accentColor = value
        ThemeState.refresh()
    }

    fun setPaletteStyle(value: PaletteStyle) {
        ShizukuSettings.getPreferences().edit()
            .putString(ShizukuSettings.Keys.KEY_PALETTE_STYLE, value.name).apply()
        paletteStyle = value
        ThemeState.refresh()
    }

    fun setAdbWithoutDeveloperOptions(enable: Boolean) {
        val applied = if (enable) applyAdbWithoutDeveloperOptions(context) else restoreDeveloperOptions(context)
        ShizukuSettings.setAdbWithoutDeveloperOptions(context, if (applied) enable else !enable)
        adbWithoutDeveloperOptions = ShizukuSettings.getAdbWithoutDeveloperOptions()
        if (!applied) {
            Toast.makeText(context, context.getString(R.string.settings_adb_without_developer_options_failed), Toast.LENGTH_LONG).show()
        }
    }

    DisposableEffect(Unit) {
        val prefs = ShizukuSettings.getPreferences()
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                ShizukuSettings.Keys.KEY_START_METHOD -> {
                    startMethod = migrateStartMethodIfNeeded(context)
                }
                ShizukuSettings.Keys.KEY_FORCE_WIRELESS_DEBUGGING -> {
                    forceWireless = ShizukuSettings.getForceWirelessDebugging()
                }
                ShizukuSettings.Keys.KEY_SYSTEM_START_METHOD -> {
                    systemStartMethod = ShizukuSettings.getSystemStartMethod()
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        AppLocale.reconcile(context)
        language = ShizukuSettings.getLanguageTag()
        writeSecureSettings = context.canWriteSecureSettings()
        fotaAgentInstalled = isFotaAgentInstalled(context)
        startMethod = migrateStartMethodIfNeeded(context)
        forceWireless = ShizukuSettings.getForceWirelessDebugging()
        systemStartMethod = ShizukuSettings.getSystemStartMethod()
        MaxHzAccessibilityService.invalidateCache()
        accessibilityBoostEnabled = MaxHzAccessibilityService.isServiceAlive ||
            runCatching { MaxHzAccessibilityService.isSettingEnabled(context) }.getOrDefault(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            scope.launch {
                phantomDisabled = withContext(Dispatchers.IO) {
                    runCatching { PhantomProcessKiller.isMonitorDisabled(context) }.getOrDefault(false)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val currentMethod = migrateStartMethodIfNeeded(context)
        startMethod = currentMethod
        forceWireless = ShizukuSettings.getForceWirelessDebugging()
        accessibilityBoostEnabled = withContext(Dispatchers.IO) {
            MaxHzAccessibilityService.invalidateCache()
            MaxHzAccessibilityService.isServiceAlive ||
                runCatching { MaxHzAccessibilityService.isSettingEnabled(context) }.getOrDefault(false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            phantomDisabled = withContext(Dispatchers.IO) {
                runCatching { PhantomProcessKiller.isMonitorDisabled(context) }.getOrDefault(false)
            }
        }
        rootAvailable = withContext(Dispatchers.IO) {
            if (currentMethod == ShizukuSettings.StartMethod.ROOT) {
                Shell.getCachedShell()?.let { cached ->
                    if (!cached.isRoot) runCatching { cached.close() }
                }
                runCatching { Shell.getShell().isRoot }.getOrDefault(false) ||
                    AdbRoot.isSupported()
            } else {
                Shell.getCachedShell()?.isRoot == true || AdbRoot.isSupported()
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
        item(key = "settings-header") {
            SectionHeader(
                title = stringResource(R.string.tab_settings),
                subtitle = stringResource(R.string.settings_header_subtitle),
                isDark = effectiveDark,
                primaryColor = primaryColor,
                expanded = headerExpanded,
                onToggle = { headerExpanded = !headerExpanded }
            )
        }

        // 1. 启动与保活（100% 原生 Shizuku-Next API）
        item(key = "section-startup") {
            Column {
                GroupHeaderWithToggle(
                    text = stringResource(R.string.settings_section_startup),
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = startupExpanded,
                    onToggle = { startupExpanded = !startupExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_root_24dp),
                        iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFDC2626),
                        title = stringResource(R.string.settings_start_on_boot),
                        subtitle = stringResource(R.string.settings_start_on_boot_subtitle),
                        checked = startOnBoot,
                        groupExpanded = startupExpanded,
                        onCheckedChange = { checked ->
                            if (checked && needsBatteryPrompt(context)) {
                                batteryPrompt = {
                                    ShizukuSettings.setStartOnBoot(context, true)
                                    startOnBoot = ShizukuSettings.getStartOnBoot(context)
                                }
                                startOnBoot = false
                            } else {
                                ShizukuSettings.setStartOnBoot(context, checked)
                                startOnBoot = ShizukuSettings.getStartOnBoot(context)
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_shield_24),
                        iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                        title = stringResource(R.string.settings_watchdog),
                        subtitle = stringResource(R.string.settings_watchdog_summary),
                        checked = watchdog,
                        groupExpanded = startupExpanded,
                        onCheckedChange = { checked ->
                            if (checked && needsBatteryPrompt(context)) {
                                batteryPrompt = {
                                    ShizukuSettings.setWatchdog(context, true)
                                    watchdog = true
                                }
                            } else {
                                ShizukuSettings.setWatchdog(context, checked)
                                watchdog = checked
                            }
                        }
                    )
                    if (watchdog) {
                        val boostAccent = if (accessibilityBoostEnabled) {
                            if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981)
                        } else {
                            if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706)
                        }
                        AdbActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_shield_24),
                            iconTint = boostAccent,
                            title = stringResource(R.string.settings_watchdog_a11y_boost_title),
                            subtitle = stringResource(
                                if (accessibilityBoostEnabled) {
                                    R.string.settings_watchdog_a11y_boost_summary_on
                                } else {
                                    R.string.settings_watchdog_a11y_boost_summary_off
                                }
                            ),
                            badgeText = stringResource(
                                if (accessibilityBoostEnabled) {
                                    R.string.settings_watchdog_a11y_boost_badge_on
                                } else {
                                    R.string.settings_watchdog_a11y_boost_badge_off
                                }
                            ),
                            badgeColor = boostAccent,
                            groupExpanded = if (accessibilityBoostEnabled) startupExpanded else true,
                            onClick = {
                                val opened = runCatching {
                                    AccessibilityHelper.launchAccessibilitySettings(
                                        context,
                                        MaxHzAccessibilityService::class.java,
                                        AccessibilityHelper.LABEL_SERVICE
                                    )
                                }.getOrDefault(false)
                                if (!opened) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            }
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SwitchItemRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_cpu_24),
                            iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                            title = stringResource(R.string.permissions_phantom),
                            subtitle = stringResource(R.string.permissions_phantom_summary),
                            checked = phantomDisabled,
                            enabled = !phantomUpdating,
                            groupExpanded = startupExpanded,
                            onCheckedChange = { checked ->
                                if (phantomUpdating) return@SwitchItemRow
                                phantomUpdating = true
                                scope.launch {
                                    val changed = withContext(Dispatchers.IO) {
                                        runCatching {
                                            if (checked) {
                                                PhantomProcessKiller.disable(context)
                                            } else {
                                                PhantomProcessKiller.restore(context)
                                            }
                                        }.getOrDefault(false)
                                    }
                                    phantomDisabled = withContext(Dispatchers.IO) {
                                        runCatching { PhantomProcessKiller.isMonitorDisabled(context) }.getOrDefault(false)
                                    }
                                    writeSecureSettings = context.canWriteSecureSettings()
                                    phantomUpdating = false
                                    if (!changed) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.permissions_phantom_failed),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_speed_24),
                        iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                        title = stringResource(R.string.settings_start_method),
                        subtitle = stringResource(startMethodLabelRes(startMethod)),
                        badgeText = stringResource(startMethodLabelRes(startMethod)),
                        groupExpanded = startupExpanded,
                        onClick = { startMethodDialog = true }
                    )
                    if (startMethod == ShizukuSettings.StartMethod.ROOT) {
                        SwitchItemRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_root_24dp),
                            iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                            title = stringResource(R.string.settings_adb_fallback),
                            subtitle = stringResource(R.string.settings_adb_fallback_summary),
                            checked = adbFallback,
                            groupExpanded = startupExpanded,
                            onCheckedChange = { checked ->
                                ShizukuSettings.setAdbFallback(checked)
                                adbFallback = checked
                            }
                        )
                    }
                    if (fotaAgentInstalled) {
                        val systemMethodLabel = stringResource(
                            if (systemStartMethod == ShizukuSettings.SYSTEM_START_EXPLOIT) {
                                R.string.settings_system_start_method_exploit
                            } else {
                                R.string.settings_system_start_method_custom
                            }
                        )
                        AdbActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_shield_24),
                            iconTint = if (effectiveDark) Color(0xFFC084FC) else Color(0xFF9333EA),
                            title = stringResource(R.string.settings_system_start_method),
                            subtitle = systemMethodLabel,
                            badgeText = systemMethodLabel,
                            groupExpanded = startupExpanded,
                            onClick = { systemStartDialog = true }
                        )
                    }
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_wadb_24),
                        iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        title = stringResource(R.string.settings_wait_for_wifi),
                        subtitle = stringResource(
                            if (forceWirelessActive) R.string.settings_unavailable_while_forcing_wireless
                            else R.string.settings_wait_for_wifi_summary
                        ),
                        checked = waitForWifi && !forceWirelessActive,
                        enabled = !forceWirelessActive,
                        groupExpanded = startupExpanded,
                        onCheckedChange = {
                            ShizukuSettings.setWaitForWifi(it)
                            waitForWifi = it
                        }
                    )
                    if (wirelessSupported) {
                        SwitchItemRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_wadb_24),
                            iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                            title = stringResource(R.string.settings_force_wireless_debugging),
                            subtitle = stringResource(
                                if (writeSecureSettings) R.string.settings_force_wireless_debugging_summary
                                else R.string.settings_needs_write_secure_settings
                            ),
                            checked = forceWireless,
                            enabled = forceWireless || writeSecureSettings,
                            groupExpanded = startupExpanded,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    ShizukuSettings.setWaitForWifi(false)
                                    waitForWifi = false
                                    ShizukuSettings.getPreferences().edit()
                                        .putBoolean(ShizukuSettings.Keys.KEY_AUTO_DISABLE_WIRELESS_DEBUGGING, false)
                                        .apply()
                                    autoDisableWireless = false
                                    if (EnvironmentUtils.isAdbWifiOverhauled() || classicPortFallback) {
                                        ShizukuSettings.setTcpMode(true)
                                        tcpMode = true
                                    }
                                }
                                ShizukuSettings.setForceWirelessDebugging(checked)
                                forceWireless = checked
                            }
                        )
                        SwitchItemRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_wadb_24),
                            iconTint = if (effectiveDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                            title = stringResource(R.string.settings_auto_disable_wireless_debugging),
                            subtitle = stringResource(
                                when {
                                    forceWirelessActive -> R.string.settings_unavailable_while_forcing_wireless
                                    !writeSecureSettings -> R.string.settings_needs_write_secure_settings
                                    else -> R.string.settings_auto_disable_wireless_debugging_summary
                                }
                            ),
                            checked = autoDisableWireless && !forceWirelessActive,
                            enabled = !forceWirelessActive && (autoDisableWireless || writeSecureSettings),
                            groupExpanded = startupExpanded,
                            onCheckedChange = {
                                ShizukuSettings.getPreferences().edit()
                                    .putBoolean(ShizukuSettings.Keys.KEY_AUTO_DISABLE_WIRELESS_DEBUGGING, it)
                                    .apply()
                                autoDisableWireless = it
                            }
                        )
                    }
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_code_24dp),
                        iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                        title = stringResource(R.string.settings_adb_without_developer_options),
                        subtitle = stringResource(
                            if (writeSecureSettings) R.string.settings_adb_without_developer_options_summary
                            else R.string.settings_needs_write_secure_settings
                        ),
                        checked = adbWithoutDeveloperOptions,
                        enabled = adbWithoutDeveloperOptions || writeSecureSettings,
                        groupExpanded = startupExpanded,
                        onCheckedChange = { checked ->
                            if (checked) adbWithoutDeveloperOptionsPrompt = true
                            else setAdbWithoutDeveloperOptions(false)
                        }
                    )
                }
            }
        }

        // 2. 无线调试与 TCP
        item(key = "section-wireless") {
            Column {
                GroupHeaderWithToggle(
                    text = stringResource(R.string.settings_section_wireless),
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = wirelessExpanded,
                    onToggle = { wirelessExpanded = !wirelessExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_baseline_link_24),
                        iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                        title = stringResource(R.string.settings_tcp_mode),
                        subtitle = stringResource(R.string.settings_tcp_mode_summary),
                        checked = tcpMode,
                        enabled = !(forceWireless && (EnvironmentUtils.isAdbWifiOverhauled() || classicPortFallback)),
                        groupExpanded = wirelessExpanded,
                        onCheckedChange = { checked ->
                            when {
                                !checked && EnvironmentUtils.getAdbTcpPort() > 0 -> closeTcpDialog = true
                                ShizukuStateMachine.isRunning() && needsRestart(ShizukuSettings.Keys.KEY_TCP_MODE, checked) -> {
                                    restartAction = {
                                        ShizukuSettings.setTcpMode(checked)
                                        tcpMode = checked
                                    }
                                    restartWifiNote = true
                                }
                                else -> {
                                    ShizukuSettings.setTcpMode(checked)
                                    tcpMode = checked
                                }
                            }
                        }
                    )
                    if (persistAdbPort || canPersistAdbPort || selinuxPermissive) {
                        SwitchItemRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_shield_24),
                            iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                            title = stringResource(R.string.settings_persist_adb_port),
                            subtitle = stringResource(R.string.settings_persist_adb_port_summary),
                            checked = persistAdbPort,
                            groupExpanded = wirelessExpanded,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    val outcome = AdbPortPersistence.setByUser(checked)
                                    persistAdbPort = ShizukuSettings.getPersistAdbPort()
                                    val message = when (outcome) {
                                        AdbPortPersistence.Outcome.APPLIED ->
                                            if (checked) R.string.settings_persist_adb_port_ok else null
                                        AdbPortPersistence.Outcome.REFUSED -> R.string.settings_persist_adb_port_refused
                                        else -> R.string.settings_persist_adb_port_unavailable
                                    }
                                    message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                                }
                            }
                        )
                    }
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_terminal_24),
                        iconTint = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                        title = stringResource(R.string.settings_tcp_port),
                        subtitle = stringResource(R.string.settings_tcp_port_current, tcpPort),
                        badgeText = tcpPort,
                        groupExpanded = wirelessExpanded,
                        onClick = { tcpPortDialog = true }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_wadb_24),
                        iconTint = if (effectiveDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                        title = stringResource(R.string.settings_legacy_pairing),
                        subtitle = stringResource(R.string.settings_legacy_pairing_summary),
                        checked = legacyPairing,
                        groupExpanded = wirelessExpanded,
                        onCheckedChange = {
                            ShizukuSettings.getPreferences().edit()
                                .putBoolean(ShizukuSettings.Keys.KEY_LEGACY_PAIRING, it)
                                .apply()
                            legacyPairing = it
                        }
                    )
                }
            }
        }

        // 3. 工具与安全
        item(key = "section-tools") {
            Column {
                GroupHeaderWithToggle(
                    text = stringResource(R.string.settings_section_tools),
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = toolsExpanded,
                    onToggle = { toolsExpanded = !toolsExpanded }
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
                        title = stringResource(R.string.settings_secure_quick_tiles),
                        subtitle = stringResource(R.string.settings_secure_quick_tiles_summary),
                        checked = secureQuickTiles,
                        groupExpanded = toolsExpanded,
                        onCheckedChange = {
                            ShizukuSettings.setSecureQuickTiles(it)
                            secureQuickTiles = it
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_shield_24),
                        iconTint = if (effectiveDark) Color(0xFFF472B6) else Color(0xFFDB2777),
                        title = stringResource(R.string.settings_require_grant_authentication),
                        subtitle = stringResource(R.string.settings_require_grant_authentication_summary),
                        checked = requireGrantAuthentication,
                        groupExpanded = toolsExpanded,
                        onCheckedChange = {
                            ShizukuSettings.setRequireGrantAuthentication(it)
                            requireGrantAuthentication = it
                        }
                    )
                }
            }
        }

        // 4. 外观与语言
        item(key = "section-appearance") {
            Column {
                GroupHeaderWithToggle(
                    text = stringResource(R.string.settings_section_appearance),
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = appearanceExpanded,
                    onToggle = { appearanceExpanded = !appearanceExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    val nightLabel = when (nightMode) {
                        AppCompatDelegate.MODE_NIGHT_NO -> stringResource(R.string.settings_theme_light)
                        AppCompatDelegate.MODE_NIGHT_YES -> stringResource(R.string.settings_theme_dark)
                        else -> stringResource(R.string.settings_theme_system)
                    }
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_outline_dark_mode_24),
                        iconTint = if (effectiveDark) Color(0xFF818CF8) else Color(0xFF4F46E5),
                        title = stringResource(R.string.settings_theme),
                        subtitle = nightLabel,
                        badgeText = nightLabel,
                        groupExpanded = appearanceExpanded,
                        onClick = { themeDialog = true }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_outline_dark_mode_24),
                        iconTint = if (effectiveDark) Color(0xFF94A3B8) else Color(0xFF475569),
                        title = stringResource(R.string.settings_black_night_theme),
                        subtitle = stringResource(R.string.settings_black_night_theme_summary),
                        checked = blackNight,
                        groupExpanded = appearanceExpanded,
                        onCheckedChange = {
                            ShizukuSettings.getPreferences().edit()
                                .putBoolean(ShizukuSettings.Keys.KEY_BLACK_NIGHT_THEME, it)
                                .apply()
                            blackNight = it
                            ThemeState.refresh()
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_sun_24),
                        iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF059669),
                        title = stringResource(R.string.settings_use_system_color),
                        subtitle = stringResource(R.string.settings_use_system_color_summary),
                        checked = useSystemColor,
                        groupExpanded = appearanceExpanded,
                        onCheckedChange = {
                            ShizukuSettings.getPreferences().edit()
                                .putBoolean(ShizukuSettings.Keys.KEY_USE_SYSTEM_COLOR, it)
                                .apply()
                            useSystemColor = it
                            ThemeState.refresh()
                        }
                    )
                    if (!useSystemColor) {
                        AdbActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_sun_24),
                            iconTint = primaryColor,
                            title = stringResource(R.string.settings_accent_color),
                            subtitle = stringResource(R.string.settings_accent_color_summary),
                            badgeText = accentColor,
                            groupExpanded = appearanceExpanded,
                            onClick = { accentDialog = true }
                        )
                        AdbActionRow(
                            isDark = effectiveDark,
                            icon = painterResource(R.drawable.ic_maxhz_chart_24),
                            iconTint = primaryColor,
                            title = stringResource(R.string.settings_palette_style),
                            subtitle = stringResource(paletteLabelRes(paletteStyle)),
                            groupExpanded = appearanceExpanded,
                            onClick = { paletteDialog = true }
                        )
                    }
                    val langLabel = if (language == AppLocale.SYSTEM) stringResource(R.string.settings_language_system)
                    else AppLocale.label(language)
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_outline_translate_24),
                        iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        title = stringResource(R.string.settings_language),
                        subtitle = langLabel,
                        badgeText = langLabel,
                        groupExpanded = appearanceExpanded,
                        onClick = { languageDialog = true }
                    )
                }
            }
        }

        // 5. 关于
        item(key = "section-about") {
            Column {
                GroupHeaderWithToggle(
                    text = stringResource(R.string.settings_section_about),
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = aboutExpanded,
                    onToggle = { aboutExpanded = !aboutExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    BasicComponent(
                        title = stringResource(R.string.app_name),
                        summary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                    )
                    BasicComponent(
                        title = stringResource(R.string.about_package),
                        summary = context.packageName,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_sync_24),
                        iconTint = primaryColor,
                        title = stringResource(R.string.settings_check_update_title),
                        subtitle = if (checkingUpdate) stringResource(R.string.settings_check_update_checking_subtitle)
                        else stringResource(R.string.settings_check_update_idle_subtitle, AppUpdater.currentVersionName()),
                        badgeText = if (checkingUpdate) stringResource(R.string.settings_check_update_checking_badge)
                        else "v${AppUpdater.currentVersionName()}",
                        enabled = !checkingUpdate,
                        groupExpanded = aboutExpanded,
                        onClick = {
                            checkingUpdate = true
                            scope.launch {
                                val result = AppUpdater.checkForUpdate(context)
                                checkingUpdate = false
                                result.onSuccess { release ->
                                    if (release != null) {
                                        availableRelease = release
                                    } else {
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.settings_check_update_up_to_date,
                                                AppUpdater.currentVersionName()
                                            ),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.settings_check_update_failed,
                                            err.localizedMessage
                                                ?: context.getString(R.string.settings_check_update_network_fallback)
                                        ),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    )
                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_sync_24),
                        iconTint = if (effectiveDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        title = stringResource(R.string.settings_auto_check_update_title),
                        subtitle = stringResource(R.string.settings_auto_check_update_subtitle),
                        checked = autoCheckUpdate,
                        groupExpanded = aboutExpanded,
                        onCheckedChange = {
                            AppUpdater.setAutoCheckEnabled(it)
                            autoCheckUpdate = it
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_help_outline_24dp),
                        iconTint = if (effectiveDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                        title = stringResource(R.string.settings_help),
                        subtitle = stringResource(R.string.settings_help_subtitle),
                        groupExpanded = aboutExpanded,
                        onClick = { CustomTabsHelper.launchUrlOrCopy(context, context.getString(R.string.help_url)) }
                    )
                }
            }
        }
    }

    restartAction?.let { action ->
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.settings_restart_dialog_title),
            onDismissRequest = { restartAction = null }
        ) {
            Text(stringResource(R.string.settings_restart_dialog_message), fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
            if (restartWifiNote) {
                Text(
                    stringResource(R.string.settings_restart_dialog_message_wifi_required).stripHtmlTags(),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { restartAction = null }
                )
                GlassPillButton(
                    text = stringResource(android.R.string.ok),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        action()
                        restartAction = null
                        ShizukuReceiverStarter.start(context, forceStart = true, userInitiated = true, reason = "settings")
                    }
                )
            }
        }
    }

    if (closeTcpDialog) {
        CenteredAppDialog(
            show = true,
            title = stringResource(android.R.string.dialog_alert_title),
            summary = stringResource(R.string.settings_tcp_mode_dialog_close_port),
            onDismissRequest = { closeTcpDialog = false }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { closeTcpDialog = false }
                )
                GlassPillButton(
                    text = stringResource(android.R.string.ok),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        closeTcpDialog = false
                        scope.launch {
                            val port = EnvironmentUtils.getAdbTcpPort()
                            val outcome = if (port > 0) AdbStarter.stopTcp(port) else null
                            ShizukuSettings.setTcpMode(false)
                            tcpMode = false
                            outcome?.takeIf { it != AdbStarter.CloseOutcome.CLOSED }?.let { result ->
                                Toast.makeText(context, closePortMessage(context, result), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }
        }
    }

    if (adbWithoutDeveloperOptionsPrompt) {
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.settings_adb_without_developer_options_confirm_title),
            summary = stringResource(R.string.settings_adb_without_developer_options_confirm_message),
            onDismissRequest = { adbWithoutDeveloperOptionsPrompt = false }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { adbWithoutDeveloperOptionsPrompt = false }
                )
                GlassPillButton(
                    text = stringResource(R.string.settings_adb_without_developer_options_confirm),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        adbWithoutDeveloperOptionsPrompt = false
                        setAdbWithoutDeveloperOptions(true)
                    }
                )
            }
        }
    }

    batteryPrompt?.let { action ->
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.tools_battery),
            summary = stringResource(R.string.snackbar_battery_optimization_settings),
            onDismissRequest = { batteryPrompt = null }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { batteryPrompt = null }
                )
                GlassPillButton(
                    text = stringResource(R.string.snackbar_action_fix),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        SettingsHelper.requestIgnoreBatteryOptimizationsPrivileged(context)
                        action()
                        batteryPrompt = null
                    }
                )
            }
        }
    }

    if (themeDialog) {
        GlassChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = listOf(
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM.toString() to stringResource(R.string.settings_theme_system),
                AppCompatDelegate.MODE_NIGHT_NO.toString() to stringResource(R.string.settings_theme_light),
                AppCompatDelegate.MODE_NIGHT_YES.toString() to stringResource(R.string.settings_theme_dark),
            ),
            selected = nightMode.toString(),
            isDark = effectiveDark,
            onDismiss = { themeDialog = false },
            onSelect = {
                val value = it.toIntOrNull() ?: AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                ShizukuSettings.getPreferences().edit().putInt(ShizukuSettings.Keys.KEY_NIGHT_MODE, value).apply()
                AppCompatDelegate.setDefaultNightMode(value)
                nightMode = value
                ThemeState.refresh()
                themeDialog = false
            }
        )
    }

    if (accentDialog) {
        GlassChoiceDialog(
            title = stringResource(R.string.settings_accent_color),
            options = AccentChoices.map { (hex, label) -> hex to stringResource(label) } +
                (CUSTOM_ACCENT to stringResource(R.string.settings_accent_custom)),
            selected = if (AccentChoices.any { it.first == accentColor }) accentColor else CUSTOM_ACCENT,
            isDark = effectiveDark,
            onDismiss = { accentDialog = false },
            onSelect = { value ->
                if (value == CUSTOM_ACCENT) {
                    accentDialog = false
                    customAccentDraft = accentColor
                    customAccentDialog = true
                } else {
                    setAccentColor(value)
                    accentDialog = false
                }
            }
        )
    }

    if (paletteDialog) {
        GlassChoiceDialog(
            title = stringResource(R.string.settings_palette_style),
            options = PaletteStyles.map { it.name to stringResource(paletteLabelRes(it)) },
            selected = paletteStyle.name,
            isDark = effectiveDark,
            onDismiss = { paletteDialog = false },
            onSelect = { name ->
                runCatching { PaletteStyle.valueOf(name) }.getOrNull()?.let { setPaletteStyle(it) }
                paletteDialog = false
            }
        )
    }

    if (customAccentDialog) {
        val normalized = normalizedAccentHex(customAccentDraft)
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.settings_accent_custom_title),
            onDismissRequest = { customAccentDialog = false }
        ) {
            GlassOutlinedTextField(
                value = customAccentDraft,
                onValueChange = { input ->
                    val digits = input.filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }.take(6)
                    customAccentDraft = if (digits.isEmpty()) "" else "#$digits"
                },
                singleLine = true,
                isError = customAccentDraft.isNotEmpty() && normalized == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                isDark = effectiveDark,
                primaryColor = primaryColor,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { customAccentDialog = false }
                )
                GlassPillButton(
                    text = stringResource(android.R.string.ok),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    enabled = normalized != null,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        normalized?.let { setAccentColor(it) }
                        customAccentDialog = false
                    }
                )
            }
        }
    }

    if (languageDialog) {
        val systemLabel = stringResource(R.string.settings_language_system)
        GlassChoiceDialog(
            title = stringResource(R.string.settings_language),
            options = ShizukuLocales.LOCALES.map { tag ->
                tag to if (tag == AppLocale.SYSTEM) systemLabel else AppLocale.label(tag)
            },
            selected = language,
            isDark = effectiveDark,
            onDismiss = { languageDialog = false },
            onSelect = { tag ->
                languageDialog = false
                language = tag
                AppLocale.select(context, tag)
                AppLocale.activityOf(context)?.recreate()
            }
        )
    }

    if (tcpPortDialog) {
        var draft by remember { mutableStateOf(tcpPort) }
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.settings_tcp_port),
            onDismissRequest = { tcpPortDialog = false }
        ) {
            GlassOutlinedTextField(
                value = draft,
                onValueChange = { s -> draft = s.filter { it.isDigit() }.take(5) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isDark = effectiveDark,
                primaryColor = primaryColor,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPillButton(
                    text = stringResource(android.R.string.cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = { tcpPortDialog = false }
                )
                GlassPillButton(
                    text = stringResource(android.R.string.ok),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val value = draft.toIntOrNull()?.takeIf { it in 1..65535 }
                        tcpPortDialog = false
                        if (value != null) {
                            if (ShizukuStateMachine.isRunning() && needsRestart(ShizukuSettings.Keys.KEY_TCP_PORT, value)) {
                                restartAction = {
                                    ShizukuSettings.setTcpPort(value)
                                    tcpPort = value.toString()
                                }
                                restartWifiNote = false
                            } else {
                                ShizukuSettings.setTcpPort(value)
                                tcpPort = value.toString()
                            }
                        }
                    }
                )
            }
        }
    }

    if (startMethodDialog) {
        val selectedDialogMethod =
            if (startMethod == ShizukuSettings.StartMethod.WIRELESS_NO_NETWORK) {
                ShizukuSettings.StartMethod.WIRELESS
            } else {
                startMethod
            }
        GlassChoiceDialog(
            title = stringResource(R.string.settings_start_method),
            options = buildList {
                if (wirelessSupported) {
                    add(ShizukuSettings.StartMethod.WIRELESS.toString() to stringResource(R.string.start_method_wireless))
                }
                add(ShizukuSettings.StartMethod.ROOT.toString() to stringResource(R.string.start_method_root))
                add(ShizukuSettings.StartMethod.USB.toString() to stringResource(R.string.start_method_usb))
                if (fotaAgentInstalled) {
                    add(ShizukuSettings.StartMethod.SYSTEM.toString() to stringResource(R.string.start_method_system))
                }
            },
            selected = selectedDialogMethod.toString(),
            isDark = effectiveDark,
            onDismiss = { startMethodDialog = false },
            onSelect = {
                val chosen = it.toIntOrNull() ?: ShizukuSettings.StartMethod.USB
                val persisted =
                    if (chosen == ShizukuSettings.StartMethod.WIRELESS && wirelessSupported && forceWireless) {
                        ShizukuSettings.StartMethod.WIRELESS_NO_NETWORK
                    } else {
                        chosen
                    }
                if (persisted == ShizukuSettings.StartMethod.SYSTEM &&
                    !ShizukuSettings.getPreferences().contains(ShizukuSettings.Keys.KEY_SYSTEM_START_METHOD)
                ) {
                    ShizukuSettings.setSystemStartMethod(ShizukuSettings.SYSTEM_START_EXPLOIT)
                    systemStartMethod = ShizukuSettings.SYSTEM_START_EXPLOIT
                }
                ShizukuSettings.setStartMethod(persisted)
                startMethod = persisted
                startMethodDialog = false
                if (persisted == ShizukuSettings.StartMethod.ROOT) {
                    scope.launch {
                        val hasRoot = withContext(Dispatchers.IO) {
                            Shell.getCachedShell()?.let { cached ->
                                if (!cached.isRoot) runCatching { cached.close() }
                            }
                            runCatching { Shell.getShell().isRoot }.getOrDefault(false) ||
                                AdbRoot.isSupported()
                        }
                        rootAvailable = hasRoot
                        if (!hasRoot) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.settings_root_selected_ungranted_toast),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        )
    }
    if (systemStartDialog && fotaAgentInstalled) {
        GlassChoiceDialog(
            title = stringResource(R.string.settings_system_start_method),
            options = listOf(
                ShizukuSettings.SYSTEM_START_EXPLOIT to stringResource(R.string.settings_system_start_method_exploit),
                ShizukuSettings.SYSTEM_START_CUSTOM to stringResource(R.string.settings_system_start_method_custom)
            ),
            selected = systemStartMethod,
            isDark = effectiveDark,
            onDismiss = { systemStartDialog = false },
            onSelect = {
                ShizukuSettings.setSystemStartMethod(it)
                systemStartMethod = it
                systemStartDialog = false
            }
        )
    }
    AppUpdateDialog(
        releaseInfo = availableRelease,
        isDark = effectiveDark,
        primaryColor = primaryColor,
        onDismiss = { availableRelease = null }
    )
}

@Composable
private fun GlassChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    CenteredAppDialog(
        show = true,
        title = title,
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEach { (value, label) ->
                ChoiceRow(
                    selected = value == selected,
                    label = label,
                    onClick = { onSelect(value) }
                )
            }
        }
        GlassPillButton(
            text = stringResource(android.R.string.cancel),
            isDark = isDark,
            style = GlassButtonStyle.Regular,
            modifier = Modifier.fillMaxWidth(),
            onClick = onDismiss
        )
    }
}

private fun needsRestart(setting: String, newValue: Any? = null): Boolean {
    val currentPort = EnvironmentUtils.getAdbTcpPort()
    return when (setting) {
        ShizukuSettings.Keys.KEY_TCP_MODE ->
            (currentPort > 0) != (newValue as? Boolean ?: ShizukuSettings.getTcpMode())
        ShizukuSettings.Keys.KEY_TCP_PORT ->
            currentPort > 0 && currentPort != (newValue as? Int ?: ShizukuSettings.getTcpPort())
        else -> false
    }
}

private fun closePortMessage(context: Context, outcome: AdbStarter.CloseOutcome): String =
    when (outcome) {
        AdbStarter.CloseOutcome.WIRELESS_IN_USE -> context.getString(R.string.settings_tcp_mode_close_wireless)
        AdbStarter.CloseOutcome.USB_DEBUGGING_OFF -> context.getString(R.string.settings_tcp_mode_close_usb_off)
        AdbStarter.CloseOutcome.KEY_STORE -> context.getString(R.string.adb_error_key_store)
        AdbStarter.CloseOutcome.NOT_LISTENING -> context.getString(R.string.settings_tcp_mode_close_nothing)
        else -> context.getString(R.string.adb_error_stop_tcp)
    }

private fun needsBatteryPrompt(context: Context): Boolean =
    !EnvironmentUtils.isTelevision() && !SettingsHelper.isIgnoringBatteryOptimizations(context)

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
        runCatching { rikka.shizuku.Shizuku.getUid() == 0 }.getOrDefault(false)
    val cachedRoot = Shell.getCachedShell()?.isRoot == true
    val migrated = when {
        runningAsRoot || cachedRoot -> ShizukuSettings.StartMethod.ROOT
        StartMethodGuard.supportsWirelessDebugging() -> ShizukuSettings.StartMethod.WIRELESS
        else -> ShizukuSettings.StartMethod.USB
    }
    ShizukuSettings.setStartMethod(migrated)
    return migrated
}
