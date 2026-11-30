package moe.shizuku.manager.ui.watch

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellCommand
import java.io.File
import java.util.Locale
import kotlin.math.abs

private data class BatterySnapshot(
    val levelPercent: String = "--",
    val statusText: String = "读取中",
    val temperatureText: String = "--",
    val voltageText: String = "--",
    val currentText: String = "--",
    val cycleCountText: String = "读取中"
)

private val CYCLE_NODES = listOf(
    "/sys/class/power_supply/battery/cycle_count",
    "/sys/class/power_supply/battery/battery_cycle"
)

/**
 * 纯只读电池信息页，绝不执行任何写入操作。
 */
@Composable
fun WatchBatteryScreen() {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(BatterySnapshot()) }

    LaunchedEffect(Unit) {
        while (isActive) {
            snapshot = withContext(Dispatchers.IO) { readBatterySnapshot(context) }
            delay(2000L)
        }
    }

    WatchScreen {
        item(key = "header") {
            WatchHeader("电池信息（只读）")
        }
        item(key = "level") {
            WatchChip(
                label = "当前电量  ${snapshot.levelPercent}",
                secondary = snapshot.statusText,
                onClick = {}
            )
        }
        item(key = "temp") {
            WatchChip(
                label = "电池温度  ${snapshot.temperatureText}",
                onClick = {}
            )
        }
        item(key = "voltage") {
            WatchChip(
                label = "电池电压  ${snapshot.voltageText}",
                onClick = {}
            )
        }
        item(key = "current") {
            WatchChip(
                label = "实时电流  ${snapshot.currentText}",
                secondary = "充放电实时参考值",
                onClick = {}
            )
        }
        item(key = "cycles") {
            WatchChip(
                label = "循环次数  ${snapshot.cycleCountText}",
                onClick = {}
            )
        }
    }
}

private fun readBatterySnapshot(context: Context): BatterySnapshot {
    val intent = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()

    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val levelPercent = if (level >= 0 && scale > 0) {
        "${(level * 100) / scale}%"
    } else {
        "不可读"
    }

    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val statusText = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "充电中"
        BatteryManager.BATTERY_STATUS_FULL -> "已充满"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "放电中"
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "未充电"
        else -> "未知状态"
    }

    val tempDeciC = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
    val temperatureText = if (tempDeciC != Int.MIN_VALUE && tempDeciC > -1000) {
        String.format(Locale.US, "%.1f ℃", tempDeciC / 10.0)
    } else {
        "不可读"
    }

    val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
    val voltageText = if (voltageMv > 0) "$voltageMv mV" else "不可读"

    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val rawCurrent = runCatching {
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: Int.MIN_VALUE
    }.getOrDefault(Int.MIN_VALUE)
    val currentText = if (rawCurrent == Int.MIN_VALUE) {
        "不可读"
    } else {
        val ma = if (abs(rawCurrent) > 10_000) rawCurrent / 1000 else rawCurrent
        "$ma mA"
    }

    val cycleCountText = readCycleCount(intent)

    return BatterySnapshot(
        levelPercent = levelPercent,
        statusText = statusText,
        temperatureText = temperatureText,
        voltageText = voltageText,
        currentText = currentText,
        cycleCountText = cycleCountText
    )
}

private fun readCycleCount(intent: Intent?): String {
    if (Build.VERSION.SDK_INT >= 34 && intent != null) {
        val extra = intent.getIntExtra("android.os.extra.CYCLE_COUNT", -1)
        if (extra >= 0) return "$extra 次"
    }

    for (path in CYCLE_NODES) {
        val value = runCatching {
            val file = File(path)
            if (file.canRead()) file.readText().trim().toIntOrNull() else null
        }.getOrNull()
        if (value != null && value >= 0) {
            return "$value 次"
        }
    }

    if (ShizukuStateMachine.isRunning()) {
        for (path in CYCLE_NODES) {
            val value = runCatching {
                runShellCommand("cat $path 2>/dev/null")?.trim()?.toIntOrNull()
            }.getOrNull()
            if (value != null && value >= 0) {
                return "$value 次"
            }
        }
    }

    return "不可读"
}
