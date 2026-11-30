package moe.shizuku.manager.ui.watch

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * 手表端安全应用冻结策略与硬编码核心防砖黑名单。
 * 任何受保护系统核心包绝不展示在可停用列表，也绝不允许执行停用命令。
 */
object FreezePolicy {

    private val VALID_PACKAGE_REGEX = Regex("^[A-Za-z0-9._]+$")

    private val PROTECTED_EXACT = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.shell",
        "com.android.vending",
        "com.android.nfc",
        "com.android.keychain",
        "com.android.certinstaller",
        "com.android.externalstorage",
        "com.android.location.fused",
        "com.android.server.telecom",
        "com.google.android.gsf",
        "com.google.android.wearable.app",
        "com.samsung.android.honeyboard",
        "moe.shizuku.privileged.api"
    )

    private val PROTECTED_PREFIXES = listOf(
        "com.samsung.android.wearable.",
        "com.samsung.android.watch.",
        "com.google.android.wearable.",
        "com.google.android.gms",
        "com.android.bluetooth",
        "com.google.android.bluetooth",
        "com.android.networkstack",
        "com.google.android.networkstack",
        "com.android.wifi",
        "com.google.android.wifi",
        "com.android.providers.",
        "com.android.inputmethod",
        "com.google.android.inputmethod",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.cellbroadcast",
        "com.google.android.cellbroadcast",
        "com.android.server."
    )

    /** 常见可安全停用的非核心预装包（包名 -> 中文展示名） */
    val RECOMMENDED: LinkedHashMap<String, String> = linkedMapOf(
        "com.samsung.android.bixby.agent" to "Bixby",
        "com.samsung.android.bixby.wakeup" to "Bixby 唤醒",
        "com.samsung.sree" to "Samsung Global Goals",
        "com.microsoft.office.outlook" to "Outlook",
        "com.sec.android.app.sbrowser" to "三星浏览器",
        "com.samsung.android.shealthmonitor" to "三星健康监测",
        "com.spotify.music" to "Spotify",
        "com.google.android.apps.youtube.music" to "YouTube Music",
        "com.google.android.apps.maps" to "Google 地图",
        "com.samsung.android.app.reminder" to "提醒"
    )

    fun isValidPackageName(pkg: String): Boolean =
        pkg.isNotEmpty() && VALID_PACKAGE_REGEX.matches(pkg) && !pkg.contains("..")

    fun isProtected(context: Context, pkg: String): Boolean {
        if (!isValidPackageName(pkg)) return true
        if (pkg == context.packageName) return true
        if (pkg in PROTECTED_EXACT) return true
        if (PROTECTED_PREFIXES.any { pkg.startsWith(it) }) return true

        val defaultImePkg = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')
        }.getOrNull()
        if (!defaultImePkg.isNullOrEmpty() && pkg == defaultImePkg) return true

        val pm = context.packageManager
        val homePkg = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        if (!homePkg.isNullOrEmpty() && pkg == homePkg) return true

        val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
        if (ai != null && (ai.flags and ApplicationInfo.FLAG_PERSISTENT) != 0) {
            return true
        }
        return false
    }
}
