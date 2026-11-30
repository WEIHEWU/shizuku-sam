package moe.shizuku.manager.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.ShizukuSettings
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 轻量化 GitHub Release 手表版应用内检查更新与下载安装器。
 * - 零第三方网络/序列化大依赖：仅使用原生 HttpURLConnection + org.json.JSONArray + 系统 DownloadManager。
 * - 严格防串包：仅筛选包含 watch 且以 .apk 结尾的非草稿 Release 资产，绝不下载手机版 APK。
 */
object AppUpdater {

    const val PREF_AUTO_CHECK_UPDATE = "auto_check_update"
    private const val PREF_LAST_AUTO_CHECK_MS = "last_auto_check_update_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private const val GITHUB_REPO = "WEIHEWU/shizuku-sam"
    private const val API_RELEASES = "https://api.github.com/repos/$GITHUB_REPO/releases?per_page=10"
    const val RELEASES_PAGE_URL = "https://github.com/$GITHUB_REPO/releases"
    private const val TIMEOUT_MS = 8000

    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val title: String,
        val changelog: String,
        val downloadUrl: String,
        val assetSize: Long,
        val htmlUrl: String
    )

    fun isAutoCheckEnabled(): Boolean {
        return runCatching {
            ShizukuSettings.getPreferences().getBoolean(PREF_AUTO_CHECK_UPDATE, true)
        }.getOrDefault(true)
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        runCatching {
            ShizukuSettings.getPreferences().edit()
                .putBoolean(PREF_AUTO_CHECK_UPDATE, enabled)
                .apply()
        }
    }

    fun shouldPerformAutoCheck(): Boolean {
        if (!isAutoCheckEnabled()) return false
        return runCatching {
            val lastCheck = ShizukuSettings.getPreferences().getLong(PREF_LAST_AUTO_CHECK_MS, 0L)
            System.currentTimeMillis() - lastCheck >= AUTO_CHECK_INTERVAL_MS
        }.getOrDefault(false)
    }

    fun markAutoCheckPerformed() {
        runCatching {
            ShizukuSettings.getPreferences().edit()
                .putLong(PREF_LAST_AUTO_CHECK_MS, System.currentTimeMillis())
                .apply()
        }
    }

    fun currentVersionName(): String = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")

    suspend fun checkForUpdate(): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonText = httpGetText(API_RELEASES)
            val releases = JSONArray(jsonText)

            for (i in 0 until releases.length()) {
                val json = releases.optJSONObject(i) ?: continue
                if (json.optBoolean("draft", false)) continue

                val assets = json.optJSONArray("assets") ?: continue
                var downloadUrl = ""
                var assetSize = 0L
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val name = asset.optString("name", "")
                    val lower = name.lowercase()
                    val url = asset.optString("browser_download_url", "")
                    if (lower.contains("watch") && lower.endsWith(".apk") && url.isNotEmpty()) {
                        downloadUrl = url
                        assetSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (downloadUrl.isEmpty()) continue

                val rawTag = json.optString("tag_name", "").trim()
                if (rawTag.isEmpty()) return@runCatching null

                val versionName = rawTag
                    .removePrefix("watch-")
                    .removePrefix("Watch-")
                    .removePrefix("v")
                    .removePrefix("V")
                val title = json.optString("name", rawTag).ifBlank { "Shizuku Sam Watch v$versionName" }
                val body = json.optString("body", "").trim().ifBlank { "性能优化与问题修复。" }
                val htmlUrl = json.optString("html_url", RELEASES_PAGE_URL).ifBlank { RELEASES_PAGE_URL }

                return@runCatching if (isNewerVersion(versionName, currentVersionName())) {
                    ReleaseInfo(
                        tagName = rawTag,
                        versionName = versionName,
                        title = title,
                        changelog = formatChangelog(body),
                        downloadUrl = downloadUrl,
                        assetSize = assetSize,
                        htmlUrl = htmlUrl
                    )
                } else {
                    null
                }
            }
            null
        }
    }

    private fun httpGetText(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Shizuku-Sam/${currentVersionName()}")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API 响应异常 (HTTP $code)")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 按数字段对比远程与本地版本号（忽略前缀 v/V 与后缀如 -next）。
     */
    fun isNewerVersion(remoteVersionName: String, localVersionName: String): Boolean {
        val remoteClean = remoteVersionName.trim().removePrefix("v").removePrefix("V")
        val localClean = localVersionName.trim().removePrefix("v").removePrefix("V")
        if (remoteClean.equals(localClean, ignoreCase = true)) return false

        val remoteNums = extractNumericParts(remoteClean)
        val localNums = extractNumericParts(localClean)
        val maxLen = maxOf(remoteNums.size, localNums.size)
        for (i in 0 until maxLen) {
            val r = remoteNums.getOrElse(i) { 0 }
            val l = localNums.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun extractNumericParts(version: String): List<Int> {
        val core = version.substringBefore('-').substringBefore('+')
        return core.split('.').mapNotNull { it.toIntOrNull() }
    }

    private fun formatChangelog(raw: String): String {
        return raw.lines()
            .filterNot { line ->
                val trimmed = line.trim()
                trimmed.startsWith("**Full Changelog**") || trimmed.startsWith("---")
            }
            .joinToString("\n") { line ->
                line.replace(Regex("^#+\\s*"), "• ")
                    .replace("**", "")
            }
            .trim()
            .ifBlank { "性能优化与问题修复。" }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }

    /**
     * 使用系统 DownloadManager 将更新包下载到应用外部下载目录，下载完成后自动通过 FileProvider 拉起系统安装器。
     */
    fun enqueueDownloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onStatusChanged: (downloading: Boolean, message: String) -> Unit
    ) {
        val appContext = context.applicationContext

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canInstall = runCatching { appContext.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
            if (!canInstall) {
                Toast.makeText(appContext, "请先允许「安装未知应用」权限，授权后再次点击下载安装", Toast.LENGTH_LONG).show()
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${appContext.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { appContext.startActivity(permIntent) }
                return
            }
        }

        val downloadsDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (downloadsDir == null) {
            onStatusChanged(false, "无法访问外部下载目录，请点击「浏览器打开」手动下载")
            return
        }
        if (!downloadsDir.exists()) {
            downloadsDir.mkdirs()
        }

        // 清理旧版本 APK 残留
        downloadsDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("Shizuku-Sam-") && file.name.endsWith(".apk")) {
                file.delete()
            }
        }

        val fileName = "Shizuku-Sam-Watch-v${release.versionName}.apk"
        val destFile = File(downloadsDir, fileName)

        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            onStatusChanged(false, "系统下载服务不可用，请使用「浏览器打开」")
            return
        }

        val request = DownloadManager.Request(Uri.parse(release.downloadUrl)).apply {
            setTitle("Shizuku Sam Watch v${release.versionName}")
            setDescription("正在下载安装包...")
            setMimeType("application/vnd.android.package-archive")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, fileName)
        }

        val downloadId = try {
            dm.enqueue(request)
        } catch (e: Throwable) {
            onStatusChanged(false, "创建下载任务失败：${e.localizedMessage ?: "未知错误"}")
            return
        }

        onStatusChanged(true, "已交由系统下载管理器后台下载，完成后将自动拉起安装器...")

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (completedId != downloadId) return

                runCatching { appContext.unregisterReceiver(this) }

                val query = DownloadManager.Query().setFilterById(downloadId)
                var success = false
                runCatching {
                    dm.query(query)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            if (statusIdx >= 0 && cursor.getInt(statusIdx) == DownloadManager.STATUS_SUCCESSFUL) {
                                success = true
                            }
                        }
                    }
                }

                if (success && destFile.exists() && destFile.length() > 100_000L) {
                    onStatusChanged(false, "下载完成，正在拉起系统安装器...")
                    installApk(appContext, destFile)
                } else {
                    onStatusChanged(false, "下载失败或文件不完整，请尝试「浏览器打开」手动下载")
                    Toast.makeText(appContext, "更新包下载失败，请尝试浏览器下载", Toast.LENGTH_LONG).show()
                }
            }
        }

        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    fun installApk(context: Context, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(installIntent)
        }.onFailure {
            Toast.makeText(context, "无法拉起系统安装器：${it.localizedMessage ?: ""}", Toast.LENGTH_LONG).show()
        }
    }
}
