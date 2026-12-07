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
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 轻量化 GitHub Release 应用内检查更新与下载安装器。
 * - 零第三方网络/序列化大依赖：仅使用原生 HttpURLConnection + org.json.JSONObject + 系统 DownloadManager。
 * - 手机端匹配 APK 资产时显式排除 watch 包，防止后续串包。
 * - 所有 UI 文案与 Toast 均使用调用方传入的带当前 Locale 的 Context 解析。
 */
object AppUpdater {

    const val PREF_AUTO_CHECK_UPDATE = "auto_check_update"
    private const val PREF_LAST_AUTO_CHECK_MS = "last_auto_check_update_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private const val GITHUB_REPO = "WEIHEWU/shizuku-sam"
    private const val API_LATEST_RELEASE = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$GITHUB_REPO/releases/latest"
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

    suspend fun checkForUpdate(context: Context): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val defaultChangelog = context.getString(R.string.update_default_changelog)
            val jsonText = httpGetText(context, API_LATEST_RELEASE)
            val json = JSONObject(jsonText)
            val rawTag = json.optString("tag_name", "").trim()
            if (rawTag.isEmpty()) return@runCatching null

            val versionName = rawTag.removePrefix("v").removePrefix("V")
            val title = json.optString("name", rawTag).ifBlank { "Shizuku Sam v$versionName" }
            val body = json.optString("body", "").trim().ifBlank { defaultChangelog }
            val htmlUrl = json.optString("html_url", RELEASES_PAGE_URL).ifBlank { RELEASES_PAGE_URL }

            var downloadUrl = ""
            var assetSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) &&
                        !name.contains("watch", ignoreCase = true) &&
                        url.isNotEmpty()
                    ) {
                        downloadUrl = url
                        assetSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }
            if (downloadUrl.isEmpty()) {
                downloadUrl = "https://github.com/$GITHUB_REPO/releases/download/$rawTag/Shizuku-Sam-v$versionName.apk"
            }

            if (isNewerVersion(versionName, currentVersionName())) {
                ReleaseInfo(
                    tagName = rawTag,
                    versionName = versionName,
                    title = title,
                    changelog = formatChangelog(body, defaultChangelog),
                    downloadUrl = downloadUrl,
                    assetSize = assetSize,
                    htmlUrl = htmlUrl
                )
            } else {
                null
            }
        }
    }

    private fun httpGetText(context: Context, urlStr: String): String {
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
                throw IllegalStateException(context.getString(R.string.update_api_error, code))
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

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

    private fun formatChangelog(raw: String, fallback: String): String {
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
            .ifBlank { fallback }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }

    fun enqueueDownloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onStatusChanged: (downloading: Boolean, message: String) -> Unit
    ) {
        val appContext = context.applicationContext

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canInstall = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
            if (!canInstall) {
                Toast.makeText(
                    context,
                    context.getString(R.string.update_install_permission_toast),
                    Toast.LENGTH_LONG
                ).show()
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(permIntent) }
                return
            }
        }

        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (downloadsDir == null) {
            onStatusChanged(false, context.getString(R.string.update_no_external_dir))
            return
        }
        if (!downloadsDir.exists()) {
            downloadsDir.mkdirs()
        }

        downloadsDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("Shizuku-Sam-") && file.name.endsWith(".apk")) {
                file.delete()
            }
        }

        val fileName = "Shizuku-Sam-v${release.versionName}.apk"
        val destFile = File(downloadsDir, fileName)

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            onStatusChanged(false, context.getString(R.string.update_no_download_manager))
            return
        }

        val request = DownloadManager.Request(Uri.parse(release.downloadUrl)).apply {
            setTitle("Shizuku Sam v${release.versionName}")
            setDescription(context.getString(R.string.update_notification_desc))
            setMimeType("application/vnd.android.package-archive")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
        }

        val downloadId = try {
            dm.enqueue(request)
        } catch (e: Throwable) {
            onStatusChanged(
                false,
                context.getString(
                    R.string.update_enqueue_failed,
                    e.localizedMessage ?: context.getString(R.string.update_unknown_error)
                )
            )
            return
        }

        val completedMsg = context.getString(R.string.update_completed_installing)
        val failedStatusMsg = context.getString(R.string.update_failed_status)
        val failedToastMsg = context.getString(R.string.update_failed_toast)
        val launchFailedFmt = context.getString(R.string.update_installer_launch_failed, "%s")

        onStatusChanged(true, context.getString(R.string.update_enqueued_status))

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
                    onStatusChanged(false, completedMsg)
                    installApk(appContext, destFile, launchFailedFmt)
                } else {
                    onStatusChanged(false, failedStatusMsg)
                    Toast.makeText(appContext, failedToastMsg, Toast.LENGTH_LONG).show()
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

    fun installApk(context: Context, apkFile: File, launchFailedFmt: String? = null) {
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
        }.onFailure { err ->
            val msg = if (launchFailedFmt != null) {
                String.format(launchFailedFmt, err.localizedMessage ?: "")
            } else {
                context.getString(R.string.update_installer_launch_failed, err.localizedMessage ?: "")
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }
}
