package moe.shizuku.manager.ui.component

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.UserHandleCompat

/** The label, or the package name when there is no application record to read one from. */
fun appLabel(pm: PackageManager, pi: PackageInfo): String =
    runCatching { pi.applicationInfo?.loadLabel(pm)?.toString() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: pi.packageName

/** The key a row in an app list is identified by (package + uid for multi-user/work profiles). */
fun appRowKey(packageName: String, uid: Int): String = "$packageName#$uid"

/** The key for a row, taken from the package record itself. */
fun PackageInfo.rowKey(): String = appRowKey(packageName, applicationInfo?.uid ?: 0)

/** The user a row belongs to, when it is not the one holding the phone, and null when it is. */
fun otherUserId(uid: Int, myUserId: Int): Int? =
    UserHandleCompat.getUserId(uid).takeIf { it != myUserId }

@Composable
fun AppIcon(pi: PackageInfo) {
    val context = LocalContext.current
    val icon = remember(pi.packageName) {
        runCatching { pi.applicationInfo!!.loadIcon(context.packageManager) }.getOrNull()
    }
    AppIcon(icon)
}

@Composable
fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon = remember(packageName) {
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }
    AppIcon(icon)
}

@Composable
private fun AppIcon(drawable: android.graphics.drawable.Drawable?) {
    val bitmap by produceState<ImageBitmap?>(null, drawable) {
        value = withContext(Dispatchers.IO) {
            runCatching { drawable?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap!!, contentDescription = null, modifier = Modifier.size(40.dp))
    } else {
        Spacer(modifier = Modifier.size(40.dp))
    }
}
