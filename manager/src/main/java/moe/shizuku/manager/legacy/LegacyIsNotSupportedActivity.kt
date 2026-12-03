package moe.shizuku.manager.legacy

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.R
import moe.shizuku.manager.app.AppActivity
import moe.shizuku.manager.ktx.toHtml
import moe.shizuku.manager.maxhz.CenteredAppDialog
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.ui.theme.ShizukuTheme
import rikka.html.text.HtmlCompat
import top.yukonga.miuix.kmp.theme.MiuixTheme

class LegacyIsNotSupportedActivity : AppActivity() {

    companion object {
        private inline val RESULT_CANCELED get() = Activity.RESULT_CANCELED
        private const val RESULT_ERROR = 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val callingComponent = callingActivity
        if (callingComponent == null) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        val ai = try {
            packageManager.getApplicationInfo(callingComponent.packageName, PackageManager.GET_META_DATA)
        } catch (e: Throwable) {
            finish()
            return
        }

        val label = try {
            ai.loadLabel(packageManager).toString()
        } catch (e: Exception) {
            ai.packageName
        }

        val v3Support = ai.metaData?.getBoolean("moe.shizuku.client.V3_SUPPORT") == true
        val titleText = if (v3Support) {
            getString(R.string.dialog_requesting_legacy_title, label)
        } else {
            getString(R.string.dialog_legacy_not_support_title, label)
        }
        val messageText = if (v3Support) {
            getString(R.string.dialog_requesting_legacy_message, label)
                .toHtml(HtmlCompat.FROM_HTML_OPTION_TRIM_WHITESPACE).toString()
        } else {
            getString(R.string.dialog_legacy_not_support_message, label)
                .toHtml(HtmlCompat.FROM_HTML_OPTION_TRIM_WHITESPACE).toString()
        }

        fun closeWithError() {
            setResult(RESULT_ERROR)
            finish()
        }

        setContent {
            ShizukuTheme {
                val isDark = LocalIsDarkTheme.current || LocalAmoledTheme.current
                val primaryColor = MaterialTheme.colorScheme.primary
                CenteredAppDialog(
                    show = true,
                    title = titleText,
                    onDismissRequest = { closeWithError() }
                ) {
                    Text(
                        text = messageText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (v3Support) {
                            GlassPillButton(
                                text = stringResource(R.string.dialog_requesting_legacy_button_open_shizuku),
                                isDark = isDark,
                                style = GlassButtonStyle.Regular,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    startActivity(
                                        Intent(this@LegacyIsNotSupportedActivity, MainActivity::class.java)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                    closeWithError()
                                }
                            )
                        }
                        GlassPillButton(
                            text = stringResource(android.R.string.ok),
                            isDark = isDark,
                            style = GlassButtonStyle.Prominent(primaryColor),
                            modifier = Modifier.weight(1f),
                            onClick = { closeWithError() }
                        )
                    }
                }
            }
        }
    }
}
