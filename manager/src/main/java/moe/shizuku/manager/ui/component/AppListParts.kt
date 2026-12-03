package moe.shizuku.manager.ui.component

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.utils.AppIconCache
import moe.shizuku.manager.utils.UserHandleCompat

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
    val targetPx = remember(density) {
        with(density) { 40.dp.roundToPx().coerceIn(48, 128) }
    }

    var bitmap by remember(packageName, userId, targetPx) {
        mutableStateOf<ImageBitmap?>(
            AppIconCache.getBitmap(packageName, userId, targetPx)?.asImageBitmap()
        )
    }

    LaunchedEffect(packageName, userId, targetPx) {
        if (bitmap == null) {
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
        }
    }

    val current = bitmap
    if (current != null) {
        Image(bitmap = current, contentDescription = null, modifier = Modifier.size(40.dp))
    } else {
        Spacer(modifier = Modifier.size(40.dp))
    }
}
