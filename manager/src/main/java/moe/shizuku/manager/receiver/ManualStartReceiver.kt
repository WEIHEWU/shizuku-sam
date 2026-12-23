package moe.shizuku.manager.receiver

import android.content.Context
import android.content.Intent

private const val CANONICAL_START_ACTION = "moe.shizuku.privileged.api.START"

class ManualStartReceiver : AuthenticatedReceiver() {

    companion object {
        internal fun isStartAction(context: Context, action: String?): Boolean {
            val applicationId = context.packageName
            return action == "$applicationId.START" || action == CANONICAL_START_ACTION
        }

        internal fun start(context: Context) {
            ShizukuReceiverStarter.start(
                context,
                reason = "manual-start",
                replaceInFlight = true
            )
        }
    }

    override fun onAuthenticated(context: Context, intent: Intent) {
        if (!isStartAction(context, intent.action)) return
        start(context)
    }
}