package moe.shizuku.manager.ui.watch

import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand

private data class FreezeAppItem(
    val packageName: String,
    val label: String
)

@Composable
fun WatchFreezeScreen(onGoHome: () -> Unit) {
    ShizukuGate(title = "安全应用冻结", onGoHome = onGoHome) {
        WatchFreezeContent()
    }
}

@Composable
private fun WatchFreezeContent() {
    val context = LocalContext.current
    val pm = context.packageManager
    val scope = rememberCoroutineScope()

    var recommended by remember { mutableStateOf<List<FreezeAppItem>>(emptyList()) }
    var disabledApps by remember { mutableStateOf<List<FreezeAppItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var reloadVersion by remember { mutableIntStateOf(0) }

    var pendingDisable by remember { mutableStateOf<FreezeAppItem?>(null) }
    var showRestoreAllConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(reloadVersion) {
        loading = recommended.isEmpty() && disabledApps.isEmpty()
        val (recList, disList) = withContext(Dispatchers.IO) {
            val rec = FreezePolicy.RECOMMENDED.mapNotNull { (pkg, fallbackLabel) ->
                if (FreezePolicy.isProtected(context, pkg)) return@mapNotNull null
                val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
                if (!ai.enabled) return@mapNotNull null
                val label = runCatching { pm.getApplicationLabel(ai).toString() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: fallbackLabel
                FreezeAppItem(pkg, label)
            }

            val rawDisabled = runShellCommand("pm list packages -d --user 0").orEmpty()
            val dis = rawDisabled.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("package:") }
                .map { it.removePrefix("package:").trim() }
                .filter { pkg ->
                    if (FreezePolicy.isProtected(context, pkg)) return@filter false
                    val state = runCatching { pm.getApplicationEnabledSetting(pkg) }.getOrDefault(-1)
                    state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                }
                .map { pkg ->
                    val fallback = FreezePolicy.RECOMMENDED[pkg] ?: pkg
                    val label = runCatching {
                        val ai = pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
                        pm.getApplicationLabel(ai).toString()
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
                    FreezeAppItem(pkg, label)
                }
                .sortedBy { it.label.lowercase() }
                .toList()

            rec to dis
        }
        recommended = recList
        disabledApps = disList
        loading = false
    }

    fun disablePackage(item: FreezeAppItem) {
        if (busy) return
        if (FreezePolicy.isProtected(context, item.packageName)) {
            Toast.makeText(context, "受系统防砖保护，禁止停用", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                runShellCommand("pm disable-user --user 0 ${item.packageName}")
            }
            busy = false
            reloadVersion++
            Toast.makeText(context, "已停用 ${item.label}", Toast.LENGTH_SHORT).show()
        }
    }

    fun enablePackage(item: FreezeAppItem) {
        if (busy) return
        if (!FreezePolicy.isValidPackageName(item.packageName)) return
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                runShellCommand("pm enable ${item.packageName}")
            }
            busy = false
            reloadVersion++
            Toast.makeText(context, "已恢复 ${item.label}", Toast.LENGTH_SHORT).show()
        }
    }

    fun restoreAll() {
        if (busy || disabledApps.isEmpty()) return
        val targets = disabledApps.filter { FreezePolicy.isValidPackageName(it.packageName) }
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                targets.forEach { item ->
                    runShellCommand("pm enable ${item.packageName}")
                }
            }
            busy = false
            reloadVersion++
            Toast.makeText(context, "已恢复 ${targets.size} 个应用", Toast.LENGTH_SHORT).show()
        }
    }

    WatchScreen {
        item(key = "restore-top") {
            WatchChip(
                label = "一键恢复全部已停用应用",
                secondary = if (disabledApps.isNotEmpty()) "当前共 ${disabledApps.size} 个可恢复" else "当前无已停用应用",
                color = if (disabledApps.isNotEmpty()) WatchColors.Amber else WatchColors.Card,
                enabled = !busy && disabledApps.isNotEmpty(),
                onClick = { showRestoreAllConfirm = true }
            )
        }

        if (loading || busy) {
            item(key = "spinner") {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .size(28.dp),
                    indicatorColor = WatchColors.Emerald
                )
            }
        }

        item(key = "header-rec") {
            WatchHeader("推荐安全精简 (${recommended.size})")
        }
        if (!loading && recommended.isEmpty()) {
            item(key = "rec-empty") {
                WatchChip(
                    label = "未检测到可精简预装",
                    secondary = "系统核心包已自动隐藏防误操作",
                    onClick = { reloadVersion++ }
                )
            }
        } else {
            items(items = recommended, key = { "rec-${it.packageName}" }) { item ->
                WatchChip(
                    label = item.label,
                    secondary = "点击停用 · ${item.packageName}",
                    enabled = !busy,
                    onClick = { pendingDisable = item }
                )
            }
        }

        item(key = "header-dis") {
            WatchHeader("已停用应用 (${disabledApps.size})")
        }
        if (!loading && disabledApps.isEmpty()) {
            item(key = "dis-empty") {
                WatchChip(
                    label = "暂无已停用应用",
                    secondary = "停用后可随时在此一键恢复",
                    onClick = { reloadVersion++ }
                )
            }
        } else {
            items(items = disabledApps, key = { "dis-${it.packageName}" }) { item ->
                WatchChip(
                    label = item.label,
                    secondary = "点击恢复 · ${item.packageName}",
                    color = WatchColors.Card,
                    enabled = !busy,
                    onClick = { enablePackage(item) }
                )
            }
        }

        item(key = "restore-bottom") {
            WatchChip(
                label = "一键恢复全部已停用应用",
                secondary = if (disabledApps.isNotEmpty()) "恢复全部 ${disabledApps.size} 个应用" else "当前无已停用应用",
                color = if (disabledApps.isNotEmpty()) WatchColors.Amber else WatchColors.Card,
                enabled = !busy && disabledApps.isNotEmpty(),
                onClick = { showRestoreAllConfirm = true }
            )
        }
    }

    pendingDisable?.let { target ->
        ConfirmDialog(
            show = true,
            title = "停用 ${target.label}？",
            message = "可执行可逆停用，随时可在「已停用应用」恢复。",
            onCancel = { pendingDisable = null },
            onConfirm = {
                pendingDisable = null
                disablePackage(target)
            }
        )
    }

    ConfirmDialog(
        show = showRestoreAllConfirm,
        title = "恢复全部已停用应用？",
        message = "将依次重新启用 ${disabledApps.size} 个已停用应用。",
        onCancel = { showRestoreAllConfirm = false },
        onConfirm = {
            showRestoreAllConfirm = false
            restoreAll()
        }
    )
}
