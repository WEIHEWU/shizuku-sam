package moe.shizuku.manager.maxhz

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.appLabel
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.utils.AccessibilityHelper
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

private data class RefreshPreset(
    val title: String,
    val subtitle: String,
    val adaptive: Boolean,
    val maxHz: Int,
    val minHz: Int
)

private val PRESETS = listOf(
    RefreshPreset("日常自适应", "10~120Hz", adaptive = true, maxHz = 120, minHz = 10),
    RefreshPreset("视频节能", "固定 60Hz", adaptive = false, maxHz = 60, minHz = 60),
    RefreshPreset("阅读护眼", "10~60Hz", adaptive = true, maxHz = 60, minHz = 10),
    RefreshPreset("游戏极速", "固定 120Hz", adaptive = false, maxHz = 120, minHz = 120)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppRulesScreen(bottomPadding: Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val isAmoled = LocalAmoledTheme.current
    val effectiveDark = isDark || isAmoled
    val primaryColor = MaterialTheme.colorScheme.primary

    var busy by remember { mutableStateOf(false) }
    var accessibilityAlive by remember { mutableStateOf(AccessibilityHelper.isInstantSwitchAlive()) }
    var accessibilityEnabled by remember { mutableStateOf(AccessibilityHelper.isInstantSwitchEnabled(context)) }
    var rules by remember { mutableStateOf(MaxHzPrefs.appRefreshRules(context)) }
    var appLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    var headerExpanded by remember { mutableStateOf(false) }
    var presetsExpanded by remember { mutableStateOf(false) }
    var rulesExpanded by remember { mutableStateOf(false) }
    var guideExpanded by remember { mutableStateOf(false) }

    var showAppPicker by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<MaxHzPrefs.AppRefreshRule?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    fun refreshState() {
        accessibilityAlive = AccessibilityHelper.isInstantSwitchAlive()
        accessibilityEnabled = AccessibilityHelper.isInstantSwitchEnabled(context)
        rules = MaxHzPrefs.appRefreshRules(context)
    }

    LaunchedEffect(Unit) {
        refreshState()
        appLabels = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            InstalledPackages.all(context, 0).associate { it.packageName to appLabel(pm, it) }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshState()
    }

    fun runShell(successMsg: String, block: () -> MaxHzShell.Result) {
        if (busy) return
        scope.launch {
            busy = true
            val res = withContext(Dispatchers.IO) {
                runCatching { block() }.getOrElse {
                    MaxHzShell.Result(-1, "", it.message ?: it.javaClass.simpleName)
                }
            }
            busy = false
            if (res.code == 0) {
                Toast.makeText(context, successMsg, Toast.LENGTH_SHORT).show()
            } else {
                val err = res.err.ifBlank { res.out }.ifBlank { "执行失败 (code=${res.code})" }
                Toast.makeText(context, err.take(120), Toast.LENGTH_LONG).show()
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
        item(key = "rules-header") {
            SectionHeader(
                title = stringResource(R.string.tab_rules),
                subtitle = "毫秒级无障碍前台感知，为不同应用独立指定最高/最低刷新率与 LTPO 策略",
                isDark = effectiveDark,
                primaryColor = primaryColor,
                expanded = headerExpanded,
                onToggle = { headerExpanded = !headerExpanded }
            )
        }

        if (busy) {
            item(key = "rules-busy") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        // 1. 无障碍即时切换引擎卡
        item(key = "instant-switch") {
            GlassCard(
                isDark = effectiveDark,
                isBlackNightTheme = isAmoled,
                tintColor = if (accessibilityAlive) primaryColor else null,
                cornerRadius = 20.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                accessibilityAlive -> "即时切换引擎运行中"
                                accessibilityEnabled -> "无障碍已勾选但需重连"
                                else -> "即时切换引擎未开启"
                            },
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        val pillBg = if (accessibilityAlive) {
                            if (effectiveDark) primaryColor.copy(alpha = 0.22f) else primaryColor.copy(alpha = 0.14f)
                        } else {
                            if (effectiveDark) Color(0x2EF87171) else Color(0xFFFFECE8)
                        }
                        val pillFg = if (accessibilityAlive) primaryColor else if (effectiveDark) Color(0xFFF87171) else Color(0xFFE5484D)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(pillBg)
                                .padding(horizontal = 8.dp, vertical = 2.5.dp)
                        ) {
                            Text(
                                text = if (accessibilityAlive) "已激活" else "待开启",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pillFg
                            )
                        }
                    }
                    Text(
                        text = "实时感知前台切换，自动触发分应用刷新率规则与游戏自动高刷加速。",
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassPillButton(
                            text = if (accessibilityAlive) "重新校验" else "一键激活 / 前往开启",
                            isDark = effectiveDark,
                            style = GlassButtonStyle.Prominent(primaryColor),
                            onClick = {
                                AccessibilityHelper.openInstantSwitchSettings(context)
                                scope.launch {
                                    delay(500)
                                    refreshState()
                                }
                            }
                        )
                        if (accessibilityAlive || accessibilityEnabled) {
                            GlassPillButton(
                                text = "停用",
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Regular,
                                onClick = {
                                    AccessibilityHelper.disableInstantSwitch(context)
                                    refreshState()
                                    Toast.makeText(context, "已关闭即时切换无障碍服务", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }
        }

        // 2. 四大场景快速预设
        item(key = "presets") {
            Column {
                GroupHeaderWithToggle(
                    text = "场景快速刷新率预设",
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = presetsExpanded,
                    onToggle = { presetsExpanded = !presetsExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (presetsExpanded) {
                            Text(
                                text = "点击下方胶囊立即对当前屏幕应用对应刷新率策略：",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PRESETS.forEach { preset ->
                                GlassPillButton(
                                    text = "${preset.title} · ${preset.subtitle}",
                                    isDark = effectiveDark,
                                    style = GlassButtonStyle.Regular,
                                    enabled = !busy,
                                    onClick = {
                                        runShell("已切换：${preset.title} (${preset.subtitle})") {
                                            if (preset.adaptive) {
                                                MaxHzController.applyAdaptiveMax(preset.maxHz, preset.minHz)
                                            } else {
                                                MaxHzController.applyStaticRefreshRate(preset.maxHz)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. 分应用刷新率规则列表
        item(key = "app-rules-list") {
            Column {
                GroupHeaderWithToggle(
                    text = "分应用刷新率规则 (${rules.size})",
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = rulesExpanded,
                    onToggle = { rulesExpanded = !rulesExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassPillButton(
                            text = "+ 添加应用规则",
                            isDark = effectiveDark,
                            style = GlassButtonStyle.Prominent(primaryColor),
                            modifier = Modifier.weight(1f),
                            onClick = { showAppPicker = true }
                        )
                        if (rules.isNotEmpty()) {
                            GlassPillButton(
                                text = "清空全部",
                                isDark = effectiveDark,
                                style = GlassButtonStyle.Danger,
                                onClick = { showClearConfirm = true }
                            )
                        }
                    }

                    if (rules.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "尚未添加分应用刷新率规则",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "可为视频、阅读、导航或游戏单独指定最高/最低 Hz",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    } else {
                        rules.forEach { rule ->
                            val label = appLabels[rule.packageName] ?: rule.packageName
                            val badge = if (rule.adaptive) "${rule.minHz}~${rule.maxHz}Hz" else "固定 ${rule.maxHz}Hz"
                            BasicComponent(
                                title = label,
                                summary = if (rulesExpanded) rule.packageName else null,
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                onClick = { editingRule = rule },
                                startAction = {
                                    Box(modifier = Modifier.padding(end = 12.dp)) {
                                        AppIcon(rule.packageName)
                                    }
                                },
                                endActions = {
                                    Text(
                                        text = badge,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryColor,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(primaryColor.copy(alpha = if (effectiveDark) 0.18f else 0.12f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                    IconButton(
                                        modifier = Modifier.size(34.dp),
                                        onClick = {
                                            MaxHzPrefs.removeAppRefreshRule(context, rule.packageName)
                                            refreshState()
                                            MaxHzService.sync(context)
                                        }
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "删除规则")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 4. 高刷解锁与 LTPO 校准
        item(key = "streaming-ltpo") {
            Column {
                GroupHeaderWithToggle(
                    text = "流媒体 120Hz 引导与 LTPO 校准",
                    isDark = effectiveDark,
                    primaryColor = primaryColor,
                    expanded = guideExpanded,
                    onToggle = { guideExpanded = !guideExpanded }
                )
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_speed_24),
                        iconTint = if (effectiveDark) Color(0xFF60A5FA) else Color(0xFF277AF6),
                        title = "流媒体 & 视频应用 120Hz 引导",
                        subtitle = "跳转开发者选项并自动定位「停用应用兼容性策略」，解除部分视频/地图锁 60Hz",
                        badgeText = "直达",
                        groupExpanded = guideExpanded,
                        onClick = {
                            CompatSettingsAutoScroller.request()
                            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching {
                                context.startActivity(intent)
                                Toast.makeText(
                                    context,
                                    if (accessibilityAlive) "已启动自动定位，请在底部关闭应用兼容性策略"
                                    else "请滑至开发者选项底部「更多设置」关闭应用兼容性策略",
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onFailure {
                                Toast.makeText(context, "无法打开开发者选项，请先在系统设置中开启", Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_chart_24),
                        iconTint = if (effectiveDark) Color(0xFF34D399) else Color(0xFF10B981),
                        title = "LTPO 自适应低频降刷校准",
                        subtitle = "校准 10~120Hz 动态降频区间，让静止画面更快回落至 10/24Hz 省电",
                        enabled = !busy,
                        groupExpanded = guideExpanded,
                        onClick = {
                            runShell("已完成 LTPO 自适应低频校准") {
                                MaxHzController.calibrateLtpoAdaptivePowerSaving()
                            }
                        }
                    )
                    AdbActionRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_restore_24),
                        iconTint = if (effectiveDark) Color(0xFFF87171) else Color(0xFFF54A45),
                        title = "恢复系统默认刷新率配置",
                        subtitle = "清除自定义 peak / min 刷新率键值，恢复原厂设置",
                        enabled = !busy,
                        groupExpanded = guideExpanded,
                        onClick = {
                            runShell("已恢复系统默认刷新率") {
                                MaxHzController.restoreRefreshRateDefaults()
                            }
                        }
                    )
                }
            }
        }
    }

    if (showAppPicker) {
        SingleAppPickerDialog(
            context = context,
            isDark = effectiveDark,
            onPick = { pkg ->
                showAppPicker = false
                editingRule = MaxHzPrefs.appRefreshRuleFor(context, pkg)
                    ?: MaxHzPrefs.AppRefreshRule(pkg, adaptive = true, maxHz = 120, minHz = 10)
            },
            onDismiss = { showAppPicker = false }
        )
    }

    editingRule?.let { current ->
        AppRefreshRuleEditorDialog(
            rule = current,
            appName = appLabels[current.packageName] ?: current.packageName,
            isDark = effectiveDark,
            primaryColor = primaryColor,
            onSave = { updated ->
                MaxHzPrefs.saveAppRefreshRule(context, updated)
                editingRule = null
                refreshState()
                MaxHzService.sync(context)
                if (!AccessibilityHelper.isInstantSwitchAlive()) {
                    Toast.makeText(context, "规则已保存；请开启上方即时切换引擎以实时生效", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "已保存 ${appLabels[updated.packageName] ?: updated.packageName} 刷新率规则", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { editingRule = null }
        )
    }

    if (showClearConfirm) {
        CenteredAppDialog(
            show = true,
            title = "清空所有分应用规则",
            summary = "确定要删除全部 ${rules.size} 条分应用刷新率规则吗？",
            onDismissRequest = { showClearConfirm = false }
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
                    onClick = { showClearConfirm = false }
                )
                GlassPillButton(
                    text = "清空",
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Danger,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        MaxHzPrefs.clearAppRefreshRules(context)
                        showClearConfirm = false
                        refreshState()
                        MaxHzService.sync(context)
                        Toast.makeText(context, "已清空分应用刷新率规则", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
}

@Composable
private fun SingleAppPickerDialog(
    context: Context,
    isDark: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var allApps by remember { mutableStateOf<List<Triple<String, String, Boolean>>>(emptyList()) }

    LaunchedEffect(Unit) {
        allApps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            InstalledPackages.all(context, 0).map { pi ->
                val isSystem = ((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                Triple(pi.packageName, appLabel(pm, pi), isSystem)
            }.sortedBy { it.second }
        }
    }

    val filtered = remember(allApps, query, showSystem) {
        val q = query.trim().lowercase()
        allApps.filter { (pkg, label, isSys) ->
            (showSystem || !isSys) &&
                (q.isEmpty() || pkg.lowercase().contains(q) || label.lowercase().contains(q))
        }
    }

    CenteredAppDialog(
        show = true,
        title = "选择要配置的应用",
        onDismissRequest = onDismiss
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索应用名称或包名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("显示系统应用", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
            Switch(checked = showSystem, onCheckedChange = { showSystem = it })
        }
        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
            items(filtered, key = { it.first }) { (pkg, label, _) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(pkg) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(pkg)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, fontSize = 13.5.sp, color = MiuixTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pkg, fontSize = 11.5.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        GlassPillButton(
            text = "取消",
            isDark = isDark,
            style = GlassButtonStyle.Regular,
            modifier = Modifier.fillMaxWidth(),
            onClick = onDismiss
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRefreshRuleEditorDialog(
    rule: MaxHzPrefs.AppRefreshRule,
    appName: String,
    isDark: Boolean,
    primaryColor: Color,
    onSave: (MaxHzPrefs.AppRefreshRule) -> Unit,
    onDismiss: () -> Unit
) {
    var adaptive by remember { mutableStateOf(rule.adaptive) }
    var maxHz by remember { mutableIntStateOf(rule.maxHz) }
    var minHz by remember { mutableIntStateOf(rule.minHz.coerceAtMost(rule.maxHz)) }

    val maxChoices = listOf(120, 90, 60, 48, 30, 24)
    val minChoices = listOf(120, 90, 60, 48, 30, 24, 10).filter { it <= maxHz }

    CenteredAppDialog(
        show = true,
        title = appName,
        summary = rule.packageName,
        onDismissRequest = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("LTPO 自适应模式", fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurface)
                Text(
                    if (adaptive) "根据画面动态在最低~最高帧率之间切换"
                    else "始终锁定为单一固定刷新率",
                    fontSize = 11.5.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            Switch(checked = adaptive, onCheckedChange = { adaptive = it })
        }

        Text(
            text = if (adaptive) "最高刷新率 (Max Hz)" else "固定刷新率 (Hz)",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            maxChoices.forEach { hz ->
                FilterChip(
                    selected = maxHz == hz,
                    onClick = {
                        maxHz = hz
                        if (minHz > hz) minHz = hz
                    },
                    label = { Text("${hz}Hz") }
                )
            }
        }

        if (adaptive) {
            Text(
                text = "最低刷新率 (Min Hz)",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                minChoices.forEach { hz ->
                    FilterChip(
                        selected = minHz == hz,
                        onClick = { minHz = hz },
                        label = { Text("${hz}Hz") }
                    )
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
                text = "保存规则",
                isDark = isDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.weight(1f),
                onClick = {
                    onSave(
                        MaxHzPrefs.AppRefreshRule(
                            packageName = rule.packageName,
                            adaptive = adaptive,
                            maxHz = maxHz,
                            minHz = if (adaptive) minHz.coerceAtMost(maxHz) else maxHz
                        )
                    )
                }
            )
        }
    }
}
