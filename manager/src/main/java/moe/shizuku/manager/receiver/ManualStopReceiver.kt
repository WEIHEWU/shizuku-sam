package moe.shizuku.manager.receiver

import android.content.Context
import android.content.Intent
import moe.shizuku.manager.start.stopShizuku

private const val CANONICAL_STOP_ACTION = "moe.shizuku.privileged.api.STOP"

class ManualStopReceiver : AuthenticatedReceiver() {

    companion object {
        internal fun isStopAction(context: Context, action: String?): Boolean {
            val applicationId = context.packageName
            return action == "$applicationId.STOP" || action == CANONICAL_STOP_ACTION
        }

        internal fun stop(context: Context) {
            stopShizuku(context)
        }
    }

    override fun onAuthenticated(context: Context, intent: Intent) {
        if (!isStopAction(context, intent.action)) return
        stop(context)
    }
}
