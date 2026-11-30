package moe.shizuku.manager.ui.watch

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.update.AppUpdater

@Composable
fun WatchSettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var startOnBoot by remember { mutableStateOf(ShizukuSettings.getStartOnBoot(context)) }
    var watchdog by remember { mutableStateOf(ShizukuSettings.getWatchdog()) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var pendingRelease by remember { mutableStateOf<AppUpdater.ReleaseInfo?>(null) }

    fun checkUpdate() {
        if (checkingUpdate || downloading) return
        checkingUpdate = true
        updateStatus = "正在检查 Watch 版本…"
        scope.launch {
            val result = AppUpdater.checkForUpdate()
            checkingUpdate = false
            result.onSuccess { release ->
                if (release != null) {
                    updateStatus = "发现 v${release.versionName}"
                    pendingRelease = release
                } else {
                    updateStatus = null
                    Toast.makeText(context, "已是最新 Watch 版", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { err ->
                updateStatus = null
                Toast.makeText(
                    context,
                    "检查失败：${err.localizedMessage ?: "网络异常"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    WatchScreen {
        item(key = "header") {
            WatchHeader("精简设置")
        }
        item(key = "boot") {
            WatchToggle(
                label = "开机自启",
                secondary = "重启解锁后自动启动服务",
                checked = startOnBoot,
                onCheckedChange = { checked ->
                    ShizukuSettings.setStartOnBoot(context, checked)
                    startOnBoot = ShizukuSettings.getStartOnBoot(context)
                }
            )
        }
        item(key = "watchdog") {
            WatchToggle(
                label = "看门狗守护",
                secondary = "服务异常退出时自动拉起",
                checked = watchdog,
                onCheckedChange = { checked ->
                    ShizukuSettings.setWatchdog(context, checked)
                    watchdog = checked
                }
            )
        }
        item(key = "update") {
            WatchChip(
                label = if (checkingUpdate) "正在检查更新…" else "检查更新",
                secondary = updateStatus ?: "当前 ${BuildConfig.VERSION_NAME} · 防串包",
                enabled = !checkingUpdate && !downloading,
                onClick = { checkUpdate() }
            )
        }
    }

    pendingRelease?.let { release ->
        val sizeText = AppUpdater.formatBytes(release.assetSize).ifBlank { "未知大小" }
        ConfirmDialog(
            show = true,
            title = "发现 v${release.versionName}",
            message = "安装包大小 $sizeText，仅下载 Watch 专用版，确认下载安装？",
            onCancel = { pendingRelease = null },
            onConfirm = {
                pendingRelease = null
                AppUpdater.enqueueDownloadAndInstall(context, release) { isDownloading, msg ->
                    downloading = isDownloading
                    updateStatus = msg
                }
            }
        )
    }
}
