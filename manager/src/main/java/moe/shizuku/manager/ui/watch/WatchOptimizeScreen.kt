package moe.shizuku.manager.ui.watch

import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.runShellCommand
import kotlin.math.abs

private data class AnimScaleOption(
    val label: String,
    val valueStr: String,
    val scale: Float
)

private val ANIM_OPTIONS = listOf(
    AnimScaleOption("原厂 1.0x", "1.0", 1.0f),
    AnimScaleOption("流畅 0.5x", "0.5", 0.5f),
    AnimScaleOption("关闭 0x", "0", 0.0f)
)

@Composable
fun WatchOptimizeScreen(onGoHome: () -> Unit) {
    ShizukuGate(title = "流畅度优化", onGoHome = onGoHome) {
        WatchOptimizeContent()
    }
}

@Composable
private fun WatchOptimizeContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentScale by remember { mutableFloatStateOf(1.0f) }
    var applyingScale by remember { mutableStateOf(false) }

    var showArtConfirm by remember { mutableStateOf(false) }
    var compiling by remember { mutableStateOf(false) }
    var compileResult by remember { mutableStateOf<String?>(null) }

    fun readScale(): Float = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        )
    }.getOrDefault(1.0f)

    LaunchedEffect(Unit) {
        currentScale = readScale()
    }

    fun applyScale(option: AnimScaleOption) {
        if (applyingScale || compiling) return
        applyingScale = true
        scope.launch {
            val v = option.valueStr
            withContext(Dispatchers.IO) {
                runShellCommand(
                    "settings put global window_animation_scale $v; " +
                        "settings put global transition_animation_scale $v; " +
                        "settings put global animator_duration_scale $v"
                )
            }
            val updated = readScale()
            currentScale = updated
            applyingScale = false
            val ok = abs(updated - option.scale) < 0.05f
            Toast.makeText(
                context,
                if (ok) "已设为 ${option.label}" else "设置未生效",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun startArtCompile() {
        if (compiling) return
        compiling = true
        compileResult = null
        scope.launch {
            val output = withContext(Dispatchers.IO) {
                runShellCommand("cmd package compile -m speed-profile -a")
            }
            compiling = false
            val success = output != null &&
                !output.contains("Failure", ignoreCase = true) &&
                !output.contains("Error", ignoreCase = true)
            compileResult = if (success) "编译完成" else "编译失败，请检查 Shizuku 状态"
            Toast.makeText(context, compileResult, Toast.LENGTH_SHORT).show()
        }
    }

    WatchScreen {
        item(key = "header-anim") {
            WatchHeader("过渡动画缩放")
        }

        ANIM_OPTIONS.forEach { option ->
            item(key = "anim-${option.valueStr}") {
                WatchRadioChip(
                    label = option.label,
                    selected = abs(currentScale - option.scale) < 0.05f,
                    enabled = !applyingScale && !compiling,
                    onClick = { applyScale(option) }
                )
            }
        }

        item(key = "header-art") {
            WatchHeader("ART 应用预编译")
        }

        if (compiling) {
            item(key = "art-progress") {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .size(30.dp),
                    indicatorColor = WatchColors.Emerald
                )
            }
            item(key = "art-running") {
                WatchChip(
                    label = "正在编译…",
                    secondary = "耗时数分钟，请勿退出",
                    color = WatchColors.Amber,
                    enabled = false,
                    onClick = {}
                )
            }
        } else {
            item(key = "art-trigger") {
                WatchChip(
                    label = "执行 speed-profile 预编译",
                    secondary = compileResult ?: "提升应用冷启动与滑动流畅度",
                    color = WatchColors.Card,
                    onClick = { showArtConfirm = true }
                )
            }
        }
    }

    ConfirmDialog(
        show = showArtConfirm,
        title = "ART 应用预编译",
        message = "建议在充电时执行，耗时数分钟，期间请勿退出。",
        onCancel = { showArtConfirm = false },
        onConfirm = {
            showArtConfirm = false
            startArtCompile()
        }
    )
}
