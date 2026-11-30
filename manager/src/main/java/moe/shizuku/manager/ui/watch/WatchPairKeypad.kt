package moe.shizuku.manager.ui.watch

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.dialog.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbInvalidPairingCodeException
import moe.shizuku.manager.adb.AdbKey
import moe.shizuku.manager.adb.AdbKeyException
import moe.shizuku.manager.adb.AdbMdns
import moe.shizuku.manager.adb.AdbPairingClient
import moe.shizuku.manager.adb.PreferenceAdbKeyStore
import java.net.ConnectException

@RequiresApi(Build.VERSION_CODES.R)
private class WatchPairController(
    appContext: Context,
    onPortDiscovered: (host: String, port: Int) -> Unit
) {
    private val adbMdns = AdbMdns(appContext, AdbMdns.TLS_PAIRING) { (host, port) ->
        if (port > 0) {
            onPortDiscovered(host, port)
        }
    }

    fun start() {
        runCatching { adbMdns.start() }
    }

    fun stop() {
        runCatching { adbMdns.stop() }
    }

    suspend fun pair(host: String, port: Int, code: String): Result<Unit> = withContext(Dispatchers.IO) {
        val key = try {
            AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
        } catch (t: Throwable) {
            return@withContext Result.failure(AdbKeyException(t))
        }
        runCatching {
            val ok = AdbPairingClient(host, port, code, key).start()
            if (!ok) {
                throw IllegalStateException("配对未完成")
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.R)
@Composable
fun WatchPairKeypadDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onPaired: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var host by remember { mutableStateOf("127.0.0.1") }
    var discoveredPort by remember { mutableStateOf<Int?>(null) }
    var manualPort by remember { mutableStateOf("") }
    var editingPort by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val controller = remember(appContext) {
        WatchPairController(appContext) { h, p ->
            host = h
            discoveredPort = p
        }
    }

    DisposableEffect(controller) {
        controller.start()
        onDispose { controller.stop() }
    }

    val effectivePort = manualPort.toIntOrNull()?.takeIf { it in 1..65535 } ?: discoveredPort ?: 0
    val canSubmit = !busy && code.length == 6 && effectivePort in 1..65535

    fun onDigit(digit: String) {
        if (busy) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        errorText = null
        if (editingPort) {
            if (manualPort.length < 5) {
                manualPort += digit
            }
        } else {
            if (code.length < 6) {
                code += digit
            }
        }
    }

    fun onBackspace() {
        if (busy) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        errorText = null
        if (editingPort) {
            if (manualPort.isNotEmpty()) manualPort = manualPort.dropLast(1)
        } else {
            if (code.isNotEmpty()) code = code.dropLast(1)
        }
    }

    fun onSubmit() {
        if (busy) return
        if (editingPort) {
            editingPort = false
            return
        }
        if (!canSubmit) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        busy = true
        errorText = null
        scope.launch {
            val result = controller.pair(host, effectivePort, code)
            busy = false
            result.onSuccess {
                onPaired()
            }.onFailure { err ->
                errorText = when (err) {
                    is ConnectException -> "无法连接端口"
                    is AdbInvalidPairingCodeException -> "配对码错误"
                    is AdbKeyException -> "密钥存储异常"
                    else -> err.message?.take(20) ?: "配对失败"
                }
            }
        }
    }

    Dialog(
        showDialog = show,
        onDismissRequest = { if (!busy) onDismiss() }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(WatchColors.Black),
            contentAlignment = Alignment.Center
        ) {
            val keyW = (maxWidth * 0.22f).coerceIn(36.dp, 54.dp)
            val keyH = (maxHeight * 0.13f).coerceIn(24.dp, 36.dp)
            val horizPad = (maxWidth * 0.10f).coerceAtLeast(12.dp)
            val vertPad = (maxHeight * 0.08f).coerceAtLeast(10.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizPad, vertical = vertPad),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // 6 位配对码槽位（或端口输入显示）
                val slotsText = if (editingPort) {
                    "端口: ${manualPort.ifEmpty { "_____" }}"
                } else {
                    buildString {
                        for (i in 0 until 6) {
                            if (i > 0) append(' ')
                            append(code.getOrNull(i) ?: '•')
                        }
                    }
                }
                Text(
                    text = slotsText,
                    color = if (editingPort) WatchColors.Amber else WatchColors.OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !busy) { editingPort = false }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )

                // 端口状态行（点击切换手动输入端口）
                val portLine = when {
                    errorText != null -> errorText!!
                    editingPort -> "输入端口后点 ✓ 返回"
                    manualPort.isNotEmpty() -> "端口 $manualPort（手动·点击改）"
                    discoveredPort != null -> "端口 $discoveredPort（自动发现）"
                    else -> "正在发现端口…（点此手动）"
                }
                Text(
                    text = portLine,
                    color = when {
                        errorText != null -> WatchColors.Error
                        editingPort -> WatchColors.Amber
                        effectivePort > 0 -> WatchColors.Emerald
                        else -> WatchColors.OnSurfaceVariant
                    },
                    fontSize = 10.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !busy) { editingPort = !editingPort }
                        .padding(vertical = 2.dp)
                )

                Spacer(Modifier.height(4.dp))

                // 3×4 大号数字键盘
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("⌫", "0", "✓")
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { key ->
                                when (key) {
                                    "⌫" -> KeypadCell(
                                        label = "⌫",
                                        width = keyW,
                                        height = keyH,
                                        bg = WatchColors.Card,
                                        fg = WatchColors.OnSurfaceVariant,
                                        enabled = !busy,
                                        onClick = { onBackspace() }
                                    )
                                    "✓" -> {
                                        val okEnabled = if (editingPort) !busy else canSubmit
                                        val okBg = if (okEnabled) WatchColors.Emerald else WatchColors.CardDim
                                        Box(
                                            modifier = Modifier
                                                .width(keyW)
                                                .height(keyH)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(okBg)
                                                .clickable(enabled = okEnabled) { onSubmit() },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (busy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    indicatorColor = Color.White
                                                )
                                            } else {
                                                Text(
                                                    text = "✓",
                                                    color = if (okEnabled) Color.White else WatchColors.OnSurfaceVariant.copy(alpha = 0.45f),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    else -> KeypadCell(
                                        label = key,
                                        width = keyW,
                                        height = keyH,
                                        bg = WatchColors.Card,
                                        fg = WatchColors.OnSurface,
                                        enabled = !busy,
                                        onClick = { onDigit(key) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadCell(
    label: String,
    width: Dp,
    height: Dp,
    bg: Color,
    fg: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
