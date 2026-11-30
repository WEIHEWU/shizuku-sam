package moe.shizuku.manager.ui.watch

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.RadioButton
import androidx.wear.compose.material.RadioButtonDefaults
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.SwitchDefaults
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.ToggleChip
import androidx.wear.compose.material.ToggleChipDefaults
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import androidx.wear.compose.material.dialog.Alert
import androidx.wear.compose.material.dialog.Dialog
import kotlinx.coroutines.launch
import moe.shizuku.manager.utils.ShizukuStateMachine
import kotlin.math.abs

@Composable
fun WatchScreen(
    listState: ScalingLazyListState = rememberScalingLazyListState(),
    content: ScalingLazyListScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    var rotaryAccum by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        runCatching { focusRequester.requestFocus() }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(WatchColors.Black),
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            state = listState,
            rotaryScrollableBehavior = null,
            autoCentering = AutoCenteringParams(itemIndex = 0),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .background(WatchColors.Black)
                .onRotaryScrollEvent { event ->
                    val delta = event.verticalScrollPixels
                    scope.launch { listState.scrollBy(delta) }
                    rotaryAccum += delta
                    if (abs(rotaryAccum) >= 36f) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        rotaryAccum = 0f
                    }
                    true
                }
                .focusRequester(focusRequester)
                .focusable(),
            content = content
        )
    }
}

@Composable
fun WatchHeader(title: String) {
    ListHeader {
        Text(
            text = title,
            color = WatchColors.OnSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun WatchChip(
    label: String,
    secondary: String? = null,
    color: Color = WatchColors.Card,
    contentColor: Color = WatchColors.OnSurface,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Chip(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        colors = ChipDefaults.chipColors(
            backgroundColor = color,
            contentColor = contentColor,
            secondaryContentColor = if (color == WatchColors.Card) WatchColors.OnSurfaceVariant else contentColor.copy(alpha = 0.85f),
            disabledBackgroundColor = WatchColors.CardDim,
            disabledContentColor = WatchColors.OnSurfaceVariant.copy(alpha = 0.55f)
        ),
        label = {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        secondaryLabel = secondary?.let { sec ->
            {
                Text(
                    text = sec,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    )
}

@Composable
fun WatchToggle(
    label: String,
    secondary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    ToggleChip(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        colors = ToggleChipDefaults.toggleChipColors(
            checkedStartBackgroundColor = WatchColors.Card,
            checkedEndBackgroundColor = WatchColors.Card,
            uncheckedStartBackgroundColor = WatchColors.Card,
            uncheckedEndBackgroundColor = WatchColors.Card,
            checkedContentColor = WatchColors.OnSurface,
            checkedSecondaryContentColor = WatchColors.OnSurfaceVariant,
            uncheckedContentColor = WatchColors.OnSurface,
            uncheckedSecondaryContentColor = WatchColors.OnSurfaceVariant
        ),
        label = {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        secondaryLabel = secondary?.let { sec ->
            {
                Text(
                    text = sec,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        toggleControl = {
            Switch(
                checked = checked,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = WatchColors.Emerald,
                    uncheckedThumbColor = WatchColors.OnSurfaceVariant,
                    uncheckedTrackColor = Color(0xFF3A3F47)
                )
            )
        }
    )
}

@Composable
fun WatchRadioChip(
    label: String,
    secondary: String? = null,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    ToggleChip(
        checked = selected,
        onCheckedChange = { if (it || !selected) onClick() },
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        colors = ToggleChipDefaults.toggleChipColors(
            checkedStartBackgroundColor = WatchColors.Card,
            checkedEndBackgroundColor = WatchColors.Card,
            uncheckedStartBackgroundColor = WatchColors.Card,
            uncheckedEndBackgroundColor = WatchColors.Card,
            checkedContentColor = WatchColors.OnSurface,
            checkedSecondaryContentColor = WatchColors.OnSurfaceVariant,
            uncheckedContentColor = WatchColors.OnSurface,
            uncheckedSecondaryContentColor = WatchColors.OnSurfaceVariant
        ),
        label = {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        secondaryLabel = secondary?.let { sec ->
            {
                Text(
                    text = sec,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        toggleControl = {
            RadioButton(
                selected = selected,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(
                    selectedRingColor = WatchColors.Emerald,
                    selectedDotColor = WatchColors.Emerald,
                    unselectedRingColor = WatchColors.OnSurfaceVariant,
                    unselectedDotColor = WatchColors.OnSurfaceVariant
                )
            )
        }
    )
}

@Composable
fun ConfirmDialog(
    show: Boolean,
    title: String,
    message: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(
        showDialog = show,
        onDismissRequest = onCancel
    ) {
        Alert(
            backgroundColor = WatchColors.Black,
            title = {
                Text(
                    text = title,
                    textAlign = TextAlign.Center,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WatchColors.OnSurface
                )
            },
            negativeButton = {
                Button(
                    onClick = onCancel,
                    colors = ButtonDefaults.secondaryButtonColors(
                        backgroundColor = WatchColors.Card,
                        contentColor = WatchColors.OnSurface
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "取消"
                    )
                }
            },
            positiveButton = {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.primaryButtonColors(
                        backgroundColor = WatchColors.Emerald,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "确认"
                    )
                }
            }
        ) {
            Text(
                text = message,
                textAlign = TextAlign.Center,
                fontSize = 12.5.sp,
                color = WatchColors.OnSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
fun rememberShizukuRunning(): Boolean {
    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    DisposableEffect(Unit) {
        val listener: (ShizukuStateMachine.State) -> Unit = {
            running = ShizukuStateMachine.isRunning()
        }
        ShizukuStateMachine.addListener(listener)
        onDispose { ShizukuStateMachine.removeListener(listener) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        ShizukuStateMachine.update()
        running = ShizukuStateMachine.isRunning()
    }
    return running
}

@Composable
fun ShizukuGate(
    title: String,
    onGoHome: () -> Unit,
    content: @Composable () -> Unit
) {
    val running = rememberShizukuRunning()
    if (!running) {
        WatchScreen {
            item { WatchHeader(title) }
            item {
                WatchChip(
                    label = "请先启动 Shizuku",
                    secondary = "点击返回主页启动服务",
                    color = WatchColors.Amber,
                    onClick = onGoHome
                )
            }
        }
    } else {
        content()
    }
}

fun String.stripHtmlTags(): String =
    replace(Regex("(?i)<\\s*br\\s*/?\\s*>"), "\n")
        .replace(Regex("(?i)<\\s*/?\\s*p\\s*>"), "\n")
        .replace(Regex("<[^>]*>"), "")
        .trim()
