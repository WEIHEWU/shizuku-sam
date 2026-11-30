package moe.shizuku.manager.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.R
import moe.shizuku.manager.maxhz.CenteredAppDialog
import moe.shizuku.manager.maxhz.GlassButtonStyle
import moe.shizuku.manager.maxhz.GlassLight
import moe.shizuku.manager.maxhz.GlassPillButton
import moe.shizuku.manager.maxhz.TitaniumDark
import moe.shizuku.manager.utils.CustomTabsHelper
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AppUpdateDialog(
    releaseInfo: AppUpdater.ReleaseInfo?,
    isDark: Boolean,
    primaryColor: Color,
    onDismiss: () -> Unit
) {
    if (releaseInfo == null) return

    val context = LocalContext.current
    var isDownloading by remember(releaseInfo) { mutableStateOf(false) }
    var statusMessage by remember(releaseInfo) { mutableStateOf<String?>(null) }

    val sizeText = remember(releaseInfo) { AppUpdater.formatBytes(releaseInfo.assetSize) }
    val baseSummary = stringResource(
        R.string.update_dialog_summary,
        AppUpdater.currentVersionName(),
        releaseInfo.versionName
    )
    val summaryLine = if (sizeText.isNotEmpty()) "$baseSummary ($sizeText)" else baseSummary

    CenteredAppDialog(
        show = true,
        title = stringResource(R.string.update_dialog_title, releaseInfo.versionName),
        summary = summaryLine,
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 220.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDark) Color(0x1EFFFFFF) else Color(0xCCFFFFFF))
                    .border(
                        1.dp,
                        if (isDark) TitaniumDark.Hairline else GlassLight.Hairline,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.update_dialog_changelog_title),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor
                    )
                    Text(
                        text = releaseInfo.changelog,
                        fontSize = 12.5.sp,
                        lineHeight = 18.5.sp,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                }
            }

            if (isDownloading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp)),
                    color = primaryColor,
                    trackColor = primaryColor.copy(alpha = 0.16f)
                )
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = if (isDownloading) primaryColor else MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPillButton(
                    text = stringResource(R.string.update_dialog_open_browser),
                    isDark = isDark,
                    style = GlassButtonStyle.Regular,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        CustomTabsHelper.launchUrlOrCopy(context, releaseInfo.htmlUrl)
                        onDismiss()
                    }
                )
                GlassPillButton(
                    text = stringResource(
                        if (isDownloading) R.string.update_dialog_downloading
                        else R.string.update_dialog_download_install
                    ),
                    isDark = isDark,
                    style = GlassButtonStyle.Prominent(primaryColor),
                    enabled = !isDownloading,
                    modifier = Modifier.weight(1.25f),
                    onClick = {
                        AppUpdater.enqueueDownloadAndInstall(
                            context = context,
                            release = releaseInfo
                        ) { downloading, msg ->
                            isDownloading = downloading
                            statusMessage = msg
                        }
                    }
                )
            }
        }
    }
}
