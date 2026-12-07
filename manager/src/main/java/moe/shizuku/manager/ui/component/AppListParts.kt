package moe.shizuku.manager.ui.component

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.maxhz.CenteredAppDialog
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassOutlinedTextField
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.utils.AppIconCache
import moe.shizuku.manager.utils.UserHandleCompat
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** The label, cached as plain String to avoid repeated APK resource mapping. */
fun appLabel(pm: PackageManager, pi: PackageInfo): String =
    AppIconCache.resolveLabel(pm, pi)

/** The key a row in an app list is identified by (package + uid for multi-user/work profiles). */
fun appRowKey(packageName: String, uid: Int): String = "$packageName#$uid"

/** The key for a row, taken from the package record itself. */
fun PackageInfo.rowKey(): String = appRowKey(packageName, applicationInfo?.uid ?: 0)

/** The user a row belongs to, when it is not the one holding the phone, and null when it is. */
fun otherUserId(uid: Int, myUserId: Int): Int? =
    UserHandleCompat.getUserId(uid).takeIf { it != myUserId }

@Composable
fun AppIcon(pi: PackageInfo) {
    val ai = pi.applicationInfo
    val userId = UserHandleCompat.getUserId(ai?.uid ?: 0)
    LazyCachedAppIcon(
        packageName = pi.packageName,
        userId = userId,
        appInfo = ai
    )
}

@Composable
fun AppIcon(packageName: String) {
    LazyCachedAppIcon(
        packageName = packageName,
        userId = UserHandleCompat.myUserId(),
        appInfo = null
    )
}

@Composable
private fun LazyCachedAppIcon(
    packageName: String,
    userId: Int,
    appInfo: ApplicationInfo?
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val effectiveDark = LocalIsDarkTheme.current || LocalAmoledTheme.current
    val targetPx = remember(density) {
        with(density) { 40.dp.roundToPx().coerceIn(48, 128) }
    }

    val cached = remember(packageName, userId, targetPx) {
        AppIconCache.getBitmap(packageName, userId, targetPx)?.asImageBitmap()
    }
    var bitmap by remember(packageName, userId, targetPx) { mutableStateOf(cached) }
    var loadFinished by remember(packageName, userId, targetPx) { mutableStateOf(cached != null) }

    LaunchedEffect(packageName, userId, targetPx) {
        if (!loadFinished) {
            val loaded = AppIconCache.loadBitmap(
                context = context.applicationContext,
                packageName = packageName,
                userId = userId,
                sizePx = targetPx,
                appInfo = appInfo
            )
            if (loaded != null) {
                bitmap = loaded.asImageBitmap()
            }
            loadFinished = true
        }
    }

    val current = bitmap
    if (current != null) {
        Image(bitmap = current, contentDescription = null, modifier = Modifier.size(40.dp))
    } else if (loadFinished) {
        // Uninstalled / unknown package fallback: built-in lightweight vector badge (0 Drawable/Bitmap retention)
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (effectiveDark) Color(0x22FFFFFF) else Color(0x140F172A)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_maxhz_apps_24),
                contentDescription = null,
                colorFilter = ColorFilter.tint(
                    if (effectiveDark) Color(0xFF94A3B8) else Color(0xFF64748B)
                ),
                modifier = Modifier.size(22.dp)
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (effectiveDark) Color(0x14FFFFFF) else Color(0x0D0F172A))
        )
    }
}

/**
 * Unified compact pill badge used inside [UnifiedAppRow] (e.g. "System", "10~120Hz", "Fixed 60Hz").
 */
@Composable
fun GlassAppBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    isDark: Boolean = LocalIsDarkTheme.current || LocalAmoledTheme.current
) {
    Text(
        text = text,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = if (isDark) 0.18f else 0.12f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

/**
 * Canonical app list row across the entire manager module.
 *
 * - Always renders a `40.dp` icon backed by [AppIconCache] (zero retained `Drawable` references),
 *   falling back to a built-in default icon when the package is uninstalled or unresolvable.
 * - Lazily resolves the display name on [AppIconCache.loadLabelAsync] only while visible in
 *   `LazyColumn`, avoiding full-device `.apk mmap` storms on screen/dialog open.
 * - Displays pure [packageName] as gray secondary subtitle and exposes [trailingContent] for
 *   switches, checkboxes, delete buttons, rule badges, or read-only system tags.
 */
@Composable
fun UnifiedAppRow(
    packageName: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    packageInfo: PackageInfo? = null,
    subtitle: String = packageName,
    contentPadding: PaddingValues = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLabelResolved: ((String) -> Unit)? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val userId = packageInfo?.applicationInfo?.uid?.let { UserHandleCompat.getUserId(it) }
        ?: UserHandleCompat.myUserId()

    val initialLabel = remember(packageName, userId, label, packageInfo) {
        label?.takeIf { it.isNotBlank() }
            ?: packageInfo?.let { AppIconCache.peekLabel(it) }
            ?: AppIconCache.peekLabel(packageName, userId)
    }
    var resolvedLabel by remember(packageName, userId, label) { mutableStateOf(initialLabel) }

    LaunchedEffect(packageName, userId, label, packageInfo) {
        if (resolvedLabel.isNullOrBlank()) {
            val loaded = AppIconCache.loadLabelAsync(
                context = context.applicationContext,
                packageName = packageName,
                pi = packageInfo,
                userId = userId
            )
            resolvedLabel = loaded
            onLabelResolved?.invoke(loaded)
        }
    }

    val displayTitle = resolvedLabel?.takeIf { it.isNotBlank() } ?: packageName

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(Modifier.width(8.dp))
        }
        if (packageInfo != null) {
            AppIcon(packageInfo)
        } else {
            AppIcon(packageName)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = trailingContent
            )
        }
    }
}

/**
 * Selection mode for [UnifiedAppPickerDialog].
 */
sealed interface AppPickerSelectionMode {
    data class Multi(
        val initialSelected: Set<String> = emptySet(),
        val confirmText: (@Composable (Int) -> String)? = null,
        val allowEmptyConfirm: Boolean = false,
        val onConfirm: (Set<String>) -> Unit
    ) : AppPickerSelectionMode

    data class Single(
        val onSelect: (String) -> Unit
    ) : AppPickerSelectionMode
}

private data class PickerAppCandidate(
    val packageInfo: PackageInfo,
    val packageName: String,
    val isSystem: Boolean,
    val cachedLabel: String?
)

/**
 * Canonical translucent liquid-glass app picker dialog backed by [CenteredAppDialog] and [UnifiedAppRow].
 *
 * Memory guarantees:
 * - Defaults to user apps only (`showSystem = false`); never calls `loadLabel(pm)` or `loadIcon(pm)`
 *   upfront across the full installed package list on dialog open.
 * - Visible rows in `LazyColumn` lazily decode icons and labels via [AppIconCache].
 * - When the user types a non-blank search query, uncached candidate labels are resolved progressively
 *   in throttled batches on `AppIconCache`'s concurrency-capped dispatcher.
 */
@Composable
fun UnifiedAppPickerDialog(
    title: String,
    onDismiss: () -> Unit,
    selectionMode: AppPickerSelectionMode,
    excludedPackages: Set<String> = emptySet(),
    extraHeaderContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val effectiveDark = LocalIsDarkTheme.current || LocalAmoledTheme.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val systemBadgeColor = if (effectiveDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    val initialSelected = (selectionMode as? AppPickerSelectionMode.Multi)?.initialSelected ?: emptySet()
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var candidates by remember { mutableStateOf<List<PickerAppCandidate>>(emptyList()) }
    var resolvedLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selected by remember(initialSelected) { mutableStateOf(initialSelected) }

    // 先过滤排除项与系统应用，严禁在打开时全量遍历调用 loadLabel(pm)
    LaunchedEffect(showSystem, excludedPackages) {
        loading = candidates.isEmpty()
        val loaded = withContext(Dispatchers.IO) {
            val seen = HashSet<String>()
            InstalledPackages.all(context, 0)
                .asSequence()
                .filter { seen.add(it.packageName) }
                .filter { pi ->
                    val pkg = pi.packageName
                    if (pkg in excludedPackages && pkg !in initialSelected) return@filter false
                    val isSystem = ((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                    showSystem || !isSystem || pkg in initialSelected
                }
                .map { pi ->
                    val isSystem = ((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                    PickerAppCandidate(
                        packageInfo = pi,
                        packageName = pi.packageName,
                        isSystem = isSystem,
                        cachedLabel = AppIconCache.peekLabel(pi)
                    )
                }
                .sortedWith(
                    compareByDescending<PickerAppCandidate> { it.packageName in initialSelected }
                        .thenBy { (it.cachedLabel ?: it.packageName).lowercase() }
                )
                .toList()
        }
        candidates = loaded
        loading = false
    }

    // 仅在用户输入搜索关键字时，按需渐进解析尚未缓存的候选包显示名，兼顾中文应用名搜索与低内存
    LaunchedEffect(query, candidates) {
        val q = query.trim()
        if (q.isEmpty() || candidates.isEmpty()) return@LaunchedEffect
        delay(120)
        val pending = candidates.filter { item ->
            item.cachedLabel == null && resolvedLabels[item.packageName] == null
        }
        if (pending.isEmpty()) return@LaunchedEffect
        val batch = LinkedHashMap<String, String>(16)
        for (item in pending) {
            val label = AppIconCache.loadLabelAsync(
                context = context.applicationContext,
                packageName = item.packageName,
                pi = item.packageInfo
            )
            batch[item.packageName] = label
            if (batch.size >= 16) {
                resolvedLabels = resolvedLabels + batch
                batch.clear()
            }
        }
        if (batch.isNotEmpty()) {
            resolvedLabels = resolvedLabels + batch
        }
    }

    val filtered = remember(candidates, query, resolvedLabels) {
        val q = query.trim()
        if (q.isEmpty()) {
            candidates
        } else {
            candidates.filter { item ->
                val label = resolvedLabels[item.packageName] ?: item.cachedLabel
                item.packageName.contains(q, ignoreCase = true) ||
                    (label != null && label.contains(q, ignoreCase = true))
            }
        }
    }

    val dialogTitle = when (selectionMode) {
        is AppPickerSelectionMode.Multi -> "$title (${selected.size})"
        is AppPickerSelectionMode.Single -> title
    }

    CenteredAppDialog(
        show = true,
        title = dialogTitle,
        onDismissRequest = onDismiss
    ) {
        extraHeaderContent?.invoke()

        GlassOutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = {
                Text(
                    text = stringResource(R.string.maxhz_search_app_hint),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                null
            },
            isDark = effectiveDark,
            primaryColor = primaryColor,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.apps_show_system_title),
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.onSurface
                )
                Switch(checked = showSystem, onCheckedChange = { showSystem = it })
            }
            if (selectionMode is AppPickerSelectionMode.Multi) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.picker_select_all_shown),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = filtered.isNotEmpty()) {
                                selected = selected + filtered.map { it.packageName }
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        text = stringResource(R.string.picker_clear_selection),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = selected.isNotEmpty()) {
                                selected = emptySet()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = primaryColor,
                trackColor = primaryColor.copy(alpha = 0.16f)
            )
        } else if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.picker_empty_apps),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 300.dp)
            ) {
                items(filtered, key = { it.packageName }) { item ->
                    val label = resolvedLabels[item.packageName] ?: item.cachedLabel
                    val checked = item.packageName in selected
                    UnifiedAppRow(
                        packageName = item.packageName,
                        label = label,
                        packageInfo = item.packageInfo,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        leadingContent = if (selectionMode is AppPickerSelectionMode.Multi) {
                            {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = primaryColor,
                                        uncheckedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            when (selectionMode) {
                                is AppPickerSelectionMode.Multi -> {
                                    selected = if (checked) selected - item.packageName else selected + item.packageName
                                }
                                is AppPickerSelectionMode.Single -> {
                                    selectionMode.onSelect(item.packageName)
                                }
                            }
                        },
                        onLabelResolved = { loaded ->
                            if (resolvedLabels[item.packageName] != loaded) {
                                resolvedLabels = resolvedLabels + (item.packageName to loaded)
                            }
                        },
                        trailingContent = if (item.isSystem) {
                            {
                                GlassAppBadge(
                                    text = stringResource(R.string.common_system_badge),
                                    color = systemBadgeColor,
                                    isDark = effectiveDark
                                )
                            }
                        } else {
                            null
                        }
                    )
                }
            }
        }

        when (selectionMode) {
            is AppPickerSelectionMode.Multi -> {
                val confirmLabel = selectionMode.confirmText?.invoke(selected.size)
                    ?: stringResource(R.string.picker_confirm_count, selected.size)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassPillButton(
                        text = stringResource(R.string.common_cancel),
                        isDark = effectiveDark,
                        style = GlassButtonStyle.Regular,
                        modifier = Modifier.weight(1f),
                        onClick = onDismiss
                    )
                    GlassPillButton(
                        text = confirmLabel,
                        isDark = effectiveDark,
                        style = GlassButtonStyle.Prominent(primaryColor),
                        enabled = selected.isNotEmpty() || selectionMode.allowEmptyConfirm,
                        modifier = Modifier.weight(1.3f),
                        onClick = { selectionMode.onConfirm(selected) }
                    )
                }
            }
            is AppPickerSelectionMode.Single -> {
                GlassPillButton(
                    text = stringResource(R.string.common_cancel),
                    isDark = effectiveDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDismiss
                )
            }
        }
    }
}
