package moe.shizuku.manager.shell

import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.Parcel
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.utils.Logger.LOGGER
import rikka.shizuku.Shizuku

object ShellBinderRequestHandler {

    private const val ACTION = "rikka.shizuku.intent.action.REQUEST_BINDER"
    private const val ORIGINAL_PACKAGE_NAME = "moe.shizuku.privileged.api"
    private const val ROOT_UID = 0
    private const val SHELL_UID = 2000

    fun handleRequest(context: Context, intent: Intent, callerUid: Int? = null): Boolean {
        if (intent.action != ACTION) {
            return false
        }

        if (callerUid != null && !isTrustedCaller(context, callerUid)) {
            LOGGER.w("Binder request from uid $callerUid refused")
            return false
        }

        val binder = intent.getBundleExtra("data")?.getBinder("binder") ?: return false
        val shizukuBinder = Shizuku.getBinder()
        if (shizukuBinder == null) {
            LOGGER.w("Binder not received or Shizuku service not running")
            return false
        }

        val data = Parcel.obtain()
        return try {
            data.writeStrongBinder(shizukuBinder)
            data.writeString(context.applicationInfo.sourceDir)
            binder.transact(1, data, null, IBinder.FLAG_ONEWAY)
            true
        } catch (e: Throwable) {
            e.printStackTrace()
            false
        } finally {
            data.recycle()
        }
    }

    private fun isTrustedCaller(context: Context, uid: Int): Boolean {
        if (uid == ROOT_UID || uid == SHELL_UID || uid == android.os.Process.myUid()) {
            return true
        }

        val packages = runCatching { context.packageManager.getPackagesForUid(uid) }
            .getOrNull()
            .orEmpty()
        for (packageName in packages) {
            if (packageName == ORIGINAL_PACKAGE_NAME) return true
            if (runCatching { AuthorizationManager.granted(packageName, uid) }
                    .getOrDefault(false)
            ) {
                return true
            }
        }
        return false
    }
}
