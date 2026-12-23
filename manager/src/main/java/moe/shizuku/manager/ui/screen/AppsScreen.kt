package moe.shizuku.manager.ui.screen

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.Manifest
import moe.shizuku.manager.R
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.authorization.GrantAuthenticator
import moe.shizuku.manager.maxhz.CenteredAppDialog
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassCard
import moe.shizuku.manager.maxhz.GlassOutlinedTextField
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.maxhz.RefractiveGlassCard
import moe.shizuku.manager.maxhz.SectionHeader
import moe.shizuku.manager.maxhz.SwitchItemRow
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.ui.component.GlassAppBadge
import moe.shizuku.manager.ui.component.UnifiedAppRow
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.utils.AppIconCache
import moe.shizuku.manager.utils.ShizukuStateMachine
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

private enum class AppAuthTab {
    ALL,
    GRANTED,
    UNGRANTED
}

private data class AppAuthItem(
    val packageInfo: PackageInfo,
    val key: String,
    val cachedLabel: String?,
    val isGranted: Boolean,
    val isSystem: Boolean
)

private fun isShizukuClientCandidate(pi: PackageInfo, isGranted: Boolean): Boolean {
    if (isGranted) return true
    val ai = pi.applicationInfo ?: return false
    val hasMeta = ai.metaData?.getBoolean("moe.shizuku.client.V3_SUPPORT", false) == true
    val requestsPerm = pi.requestedPermissions?.contains(Manifest.permission.API_V23) == true
    return hasMeta || requestsPerm
}

@Composable
fun AppsScreen(
    bottomPadding: Dp,
    onGrantedCount: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val isAmoled = LocalAmoledTheme.current
    val effectiveDark = isDark || isAmoled
    val primaryColor = MaterialTheme.colorScheme.primary
    val systemBadgeColor = if (effectiveDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    var visibleItems by remember { mutableStateOf<List<AppAuthItem>>(emptyList()) }
    var resolvedLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var totalGrantedCount by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(AppAuthTab.ALL) }
    var showSystemApps by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var version by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var headerExpanded by remember { mutableStateOf(false) }
    var permissionLimited by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener: (ShizukuStateMachine.State) -> Unit = {
            running = it == ShizukuStateMachine.State.RUNNING
        }
        ShizukuStateMachine.addListener(listener)
        onDispose { ShizukuStateMachine.removeListener(listener) }
    }

    LaunchedEffect(running, refreshKey, version, showSystemApps) {
        if (!running) {
            visibleItems = emptyList()
            totalGrantedCount = 0
            loading = false
            return@LaunchedEffect
        }

        loading = visibleItems.isEmpty()
        val (resolvedItems, grantedTotal) = withContext(Dispatchers.IO) {
            val rawPkgs = runCatching {
                AuthorizationManager.getPackages(exclude = listOf(context.packageName))
            }.getOrDefault(emptyList())

            val grantedKeys = HashSet<String>(rawPkgs.size)
            val candidates = ArrayList<PackageInfo>(rawPkgs.size)
            for (pi in rawPkgs) {
                val uid = pi.applicationInfo?.uid ?: continue
                val key = pi.rowKey()
                val granted = runCatching {
                    AuthorizationManager.granted(pi.packageName, uid)
                }.getOrDefault(false)
                if (granted) grantedKeys.add(key)
                if (isShizukuClientCandidate(pi, granted)) {
                    candidates.add(pi)
                }
            }

            // 先过滤系统应用，且不批量调用 loadLabel(pm)，仅由 LazyColumn 可见项异步懒加载
            val filtered = if (showSystemApps) {
                candidates
            } else {
                candidates.filter { pi ->
                    val isSystem = ((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                    !isSystem || pi.rowKey() in grantedKeys
                }
            }

            val items = filtered.map { pi ->
                val key = pi.rowKey()
                val isSystem = ((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                AppAuthItem(
                    packageInfo = pi,
                    key = key,
                    cachedLabel = AppIconCache.peekLabel(pi),
                    isGranted = key in grantedKeys,
                    isSystem = isSystem
                )
            }.sortedWith(
                compareByDescending<AppAuthItem> { it.isGranted }
                    .thenBy { (it.cachedLabel ?: it.packageInfo.packageName).lowercase() }
            )

            items to grantedKeys.size
        }
        visibleItems = resolvedItems
        totalGrantedCount = grantedTotal
        loading = false
    }

    // 仅在输入搜索关键字时按需渐进解析未缓存候选的应用名称
    LaunchedEffect(query, visibleItems) {
        val q = query.trim()
        if (q.isEmpty() || visibleItems.isEmpty()) return@LaunchedEffect
        delay(120)
        val pending = visibleItems.filter { item ->
            item.cachedLabel == null && resolvedLabels[item.key] == null
        }
        if (pending.isEmpty()) return@LaunchedEffect
        val batch = LinkedHashMap<String, String>(16)
        for (item in pending) {
            val loaded = AppIconCache.loadLabelAsync(
                context = context.applicationContext,
                packageName = item.packageInfo.packageName,
                pi = item.packageInfo
            )
            batch[item.key] = loaded
            if (batch.size >= 16) {
                resolvedLabels = resolvedLabels + batch
                batch.clear()
            }
        }
        if (batch.isNotEmpty()) {
            resolvedLabels = resolvedLabels + batch
        }
    }

    LaunchedEffect(totalGrantedCount) {
        onGrantedCount(totalGrantedCount)
    }

    val allCount = visibleItems.size
    val grantedCount = remember(visibleItems) {
        visibleItems.count { it.isGranted }
    }
    val ungrantedCount = (allCount - grantedCount).coerceAtLeast(0)

    val shown = remember(visibleItems, selectedTab, query, resolvedLabels) {
        val q = query.trim()
        val byTab = when (selectedTab) {
            AppAuthTab.ALL -> visibleItems
            AppAuthTab.GRANTED -> visibleItems.filter { it.isGranted }
            AppAuthTab.UNGRANTED -> visibleItems.filter { !it.isGranted }
        }
        if (q.isEmpty()) {
            byTab
        } else {
            byTab.filter { item ->
                val label = resolvedLabels[item.key] ?: item.cachedLabel
                item.packageInfo.packageName.contains(q, ignoreCase = true) ||
                    (label != null && label.contains(q, ignoreCase = true))
            }
        }
    }

    fun toggleGrant(pi: PackageInfo, grant: Boolean) {
        val uid = pi.applicationInfo?.uid ?: return
        if (!grant) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching { AuthorizationManager.revoke(pi.packageName, uid) }
                }
                if (res.exceptionOrNull() is SecurityException) {
                    permissionLimited = true
                }
                version++
            }
            return
        }
        val host = activity ?: return
        scope.launch {
            if (!GrantAuthenticator.authenticate(host)) return@launch
            val res = withContext(Dispatchers.IO) {
                runCatching { AuthorizationManager.grant(pi.packageName, uid) }
            }
            if (res.exceptionOrNull() is SecurityException) {
                permissionLimited = true
            }
            version++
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
        item(key = "apps-header") {
            SectionHeader(
                title = stringResource(R.string.tab_apps),
                subtitle = if (running) {
                    stringResource(R.string.apps_header_subtitle_running, grantedCount)
                } else {
                    stringResource(R.string.apps_header_subtitle_stopped)
                },
                isDark = effectiveDark,
                primaryColor = primaryColor,
                expanded = headerExpanded,
                onToggle = { headerExpanded = !headerExpanded }
            )
        }

        if (!running) {
            item(key = "apps-stopped") {
                GlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.status_stopped_short),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.apps_stopped_hint),
                            fontSize = 12.5.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        GlassPillButton(
                            text = stringResource(R.string.action_start),
                            isDark = effectiveDark,
                            style = GlassButtonStyle.Prominent(primaryColor),
                            onClick = {
                                ShizukuReceiverStarter.start(context, userInitiated = true, reason = "apps-start")
                            }
                        )
                    }
                }
            }
        } else {
            item(key = "apps-controls") {
                RefractiveGlassCard(
                    isDark = effectiveDark,
                    isBlackNightTheme = isAmoled,
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassOutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.weight(1f),
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.app_management_search_hint),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (query.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { query = "" }) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                isDark = effectiveDark,
                                primaryColor = primaryColor
                            )
                            IconButton(
                                onClick = { refreshKey++ },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (effectiveDark) Color(0x18FFFFFF) else Color(0x100F172A))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = primaryColor
                                )
                            }
                        }

                        val tabItems = listOf(
                            Triple(AppAuthTab.ALL, stringResource(R.string.apps_tab_all), allCount),
                            Triple(AppAuthTab.GRANTED, stringResource(R.string.apps_tab_granted), grantedCount),
                            Triple(AppAuthTab.UNGRANTED, stringResource(R.string.apps_tab_ungranted), ungrantedCount)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (effectiveDark) Color(0x18FFFFFF) else Color(0x120F172A))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            tabItems.forEach { (tab, label, count) ->
                                val selected = selectedTab == tab
                                val bg = when {
                                    selected && effectiveDark -> primaryColor.copy(alpha = 0.28f)
                                    selected -> Color.White
                                    else -> Color.Transparent
                                }
                                val border = when {
                                    selected && effectiveDark -> primaryColor.copy(alpha = 0.55f)
                                    selected -> primaryColor.copy(alpha = 0.30f)
                                    else -> Color.Transparent
                                }
                                val fg = if (selected) {
                                    primaryColor
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(bg)
                                        .border(1.dp, border, RoundedCornerShape(11.dp))
                                        .clickable { selectedTab = tab }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$label ($count)",
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    SwitchItemRow(
                        isDark = effectiveDark,
                        icon = painterResource(R.drawable.ic_maxhz_apps_24),
                        iconTint = primaryColor,
                        title = stringResource(R.string.apps_show_system_title),
                        subtitle = stringResource(R.string.apps_show_system_subtitle),
                        checked = showSystemApps,
                        groupExpanded = headerExpanded,
                        onCheckedChange = { showSystemApps = it }
                    )
                }
            }

            if (loading) {
                item(key = "apps-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = primaryColor)
                    }
                }
            } else if (shown.isEmpty()) {
                item(key = "apps-empty") {
                    GlassCard(
                        isDark = effectiveDark,
                        isBlackNightTheme = isAmoled,
                        cornerRadius = 20.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (query.isNotBlank()) R.string.apps_empty_search_title
                                    else R.string.apps_empty_tab_title
                                ),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    if (query.isNotBlank()) R.string.apps_empty_search_subtitle
                                    else R.string.apps_empty_tab_subtitle
                                ),
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
            } else {
                items(
                    items = shown,
                    key = { it.key }
                ) { item ->
                    val pi = item.packageInfo
                    val isGranted = item.isGranted
                    val label = resolvedLabels[item.key] ?: item.cachedLabel
                    GlassCard(
                        isDark = effectiveDark,
                        isBlackNightTheme = isAmoled,
                        cornerRadius = 18.dp,
                        onClick = { toggleGrant(pi, !isGranted) }
                    ) {
                        UnifiedAppRow(
                            packageName = pi.packageName,
                            label = label,
                            packageInfo = pi,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                            onLabelResolved = { loaded ->
                                if (resolvedLabels[item.key] != loaded) {
                                    resolvedLabels = resolvedLabels + (item.key to loaded)
                                }
                            },
                            trailingContent = {
                                if (showSystemApps && item.isSystem) {
                                    GlassAppBadge(
                                        text = stringResource(R.string.common_system_badge),
                                        color = systemBadgeColor,
                                        isDark = effectiveDark
                                    )
                                }
                                Switch(
                                    checked = isGranted,
                                    onCheckedChange = { toggleGrant(pi, it) }
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (permissionLimited) {
        CenteredAppDialog(
            show = true,
            title = stringResource(R.string.app_management_dialog_adb_is_limited_title),
            summary = stringResource(R.string.app_management_dialog_adb_is_limited_message),
            onDismissRequest = { permissionLimited = false }
        ) {
            GlassPillButton(
                text = stringResource(android.R.string.ok),
                isDark = effectiveDark,
                style = GlassButtonStyle.Prominent(primaryColor),
                modifier = Modifier.fillMaxWidth(),
                onClick = { permissionLimited = false }
            )
        }
    }
}
