package moe.shizuku.manager.ui.watch

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
import androidx.fragment.app.FragmentActivity
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.authorization.GrantAuthenticator

private data class WatchAppEntry(
    val packageInfo: PackageInfo,
    val label: String,
    val uid: Int,
    val granted: Boolean
) {
    val key: String get() = "${packageInfo.packageName}:$uid"
}

@Composable
fun WatchAppsScreen(onGoHome: () -> Unit) {
    ShizukuGate(title = "应用授权", onGoHome = onGoHome) {
        WatchAppsContent()
    }
}

@Composable
private fun WatchAppsContent() {
    val context = LocalContext.current
    val pm = context.packageManager
    val activity = remember(context) { context.findFragmentActivity() }
    val scope = rememberCoroutineScope()

    var entries by remember { mutableStateOf<List<WatchAppEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var permissionLimited by remember { mutableStateOf(false) }
    var reloadVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        loading = entries.isEmpty()
        entries = withContext(Dispatchers.IO) {
            val pkgs = runCatching {
                AuthorizationManager.getPackages(exclude = listOf(context.packageName))
            }.getOrDefault(emptyList())

            pkgs.mapNotNull { pi ->
                val uid = pi.applicationInfo?.uid ?: return@mapNotNull null
                val granted = runCatching {
                    AuthorizationManager.granted(pi.packageName, uid)
                }.getOrDefault(false)
                val label = resolveAppLabel(pm, pi)
                WatchAppEntry(pi, label, uid, granted)
            }.sortedWith(
                compareByDescending<WatchAppEntry> { it.granted }
                    .thenBy { it.label.lowercase() }
            )
        }
        loading = false
    }

    fun toggleGrant(entry: WatchAppEntry, grant: Boolean) {
        if (!grant) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching { AuthorizationManager.revoke(entry.packageInfo.packageName, entry.uid) }
                }
                if (res.exceptionOrNull() is SecurityException) {
                    permissionLimited = true
                }
                reloadVersion++
            }
            return
        }
        val host = activity ?: return
        scope.launch {
            if (!GrantAuthenticator.authenticate(host)) return@launch
            val res = withContext(Dispatchers.IO) {
                runCatching { AuthorizationManager.grant(entry.packageInfo.packageName, entry.uid) }
            }
            if (res.exceptionOrNull() is SecurityException) {
                permissionLimited = true
            }
            reloadVersion++
        }
    }

    val grantedCount = remember(entries) { entries.count { it.granted } }

    WatchScreen {
        item(key = "header") {
            WatchHeader("应用授权 ($grantedCount/${entries.size})")
        }
        if (permissionLimited) {
            item(key = "perm-limited") {
                WatchChip(
                    label = "授权权限受限",
                    secondary = "当前模式无法修改部分应用授权",
                    color = WatchColors.Amber,
                    onClick = { permissionLimited = false }
                )
            }
        }
        if (loading) {
            item(key = "loading") {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .size(28.dp),
                    indicatorColor = WatchColors.Emerald
                )
            }
        } else if (entries.isEmpty()) {
            item(key = "empty") {
                WatchChip(
                    label = "暂无可授权应用",
                    secondary = "未检测到声明 Shizuku 的应用",
                    onClick = { reloadVersion++ }
                )
            }
        } else {
            items(items = entries, key = { it.key }) { entry ->
                WatchToggle(
                    label = entry.label,
                    secondary = entry.packageInfo.packageName,
                    checked = entry.granted,
                    onCheckedChange = { toggleGrant(entry, it) }
                )
            }
        }
    }
}

private fun resolveAppLabel(pm: PackageManager, pi: PackageInfo): String {
    val ai = pi.applicationInfo ?: return pi.packageName
    return runCatching { pm.getApplicationLabel(ai).toString() }
        .getOrDefault(pi.packageName)
        .ifBlank { pi.packageName }
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is FragmentActivity) return ctx
        ctx = ctx.baseContext
    }
    return ctx as? FragmentActivity
}
