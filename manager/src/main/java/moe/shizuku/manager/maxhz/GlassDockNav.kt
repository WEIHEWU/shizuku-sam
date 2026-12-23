package moe.shizuku.manager.maxhz

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import kotlin.math.abs
import kotlin.math.roundToInt

val GLASS_DOCK_HEIGHT_DP = 58.dp
val GLASS_DOCK_CLEARANCE_DP = 88.dp

private val DOCK_HORIZONTAL_PADDING = 6.dp
private val DOCK_PILL_HEIGHT = 46.dp
private val DOCK_LENS_HEIGHT = 74.dp
private val DOCK_VERTICAL_OVERFLOW = 10.dp
private val DOCK_RUBBER_MAX_PULL = 16.dp
private const val LENS_HOLD_DELAY_MS = 105L
private const val LENS_MAX_STRETCH = 0.28f
private const val LENS_VELOCITY_STRETCH_FACTOR = 0.00018f
private const val LENS_MAGNIFICATION_DELTA = 0.24f

@DrawableRes
private fun dockTabIconRes(index: Int): Int = when (index) {
    0 -> R.drawable.ic_system_icon
    1 -> R.drawable.ic_maxhz_apps_24
    2 -> R.drawable.ic_maxhz_cpu_24
    3 -> R.drawable.ic_maxhz_speed_24
    else -> R.drawable.ic_settings_outline_24dp
}

/**
 * Pure slot lookup for the interactive liquid-glass dock: maps a horizontal center coordinate [xPx]
 * inside the inner dock track `[startOffsetPx, startOffsetPx + slotWidthPx * slotCount]` to the
 * closest tab index.
 */
internal fun nearestDockSlot(
    xPx: Float,
    startOffsetPx: Float,
    slotWidthPx: Float,
    slotCount: Int
): Int {
    if (slotCount <= 1 || slotWidthPx <= 0f) return 0
    val relative = (xPx - startOffsetPx) / slotWidthPx - 0.5f
    return relative.roundToInt().coerceIn(0, slotCount - 1)
}

/**
 * Apple-style rubber-band resistance beyond `[minPx, maxPx]`: 1:1 tracking inside bounds, smooth
 * asymptotic damping `(1 - 1 / (overshoot * c / maxPull + 1)) * maxPull` outside bounds.
 */
internal fun rubberBandClamp(
    valuePx: Float,
    minPx: Float,
    maxPx: Float,
    maxPullPx: Float,
    resistance: Float = 0.55f
): Float {
    if (minPx >= maxPx) return minPx
    if (valuePx in minPx..maxPx) return valuePx
    if (maxPullPx <= 0f) return valuePx.coerceIn(minPx, maxPx)
    val overshoot = if (valuePx < minPx) minPx - valuePx else valuePx - maxPx
    val damped = (1f - 1f / (overshoot * resistance / maxPullPx + 1f)) * maxPullPx
    return if (valuePx < minPx) minPx - damped else maxPx + damped
}

/**
 * Volume-preserving horizontal stretch factor driven by pointer velocity while the liquid-glass
 * lens is popped out. Clamped to `[0f, maxStretch]` so fast swipes elongate naturally without
 * distorting readability.
 */
internal fun liquidVelocityStretch(
    velocityPxPerSec: Float,
    lensAmount: Float,
    factor: Float = LENS_VELOCITY_STRETCH_FACTOR,
    maxStretch: Float = LENS_MAX_STRETCH
): Float {
    if (lensAmount <= 0.01f) return 0f
    val raw = abs(velocityPxPerSec) * factor
    return raw.coerceIn(0f, maxStretch) * (lensAmount * 1.4f).coerceIn(0f, 1f)
}

/**
 * 酷安同款 5 栏液态玻璃悬浮底栏（按住/拖动冒出真折射 + 微色散放大透镜）：
 * - 静止态：半透明液态玻璃胶囊底座 + 135° 菲涅尔高光细边 + 图标文字双层页签；
 * - 按住 / 拖动：选中胶囊弹簧膨胀为上下凸出底栏的真光学透镜（1.24x 实时放大 + SDF 边缘折射 +
 *   RGB 微色散 + 45° 菲涅尔亮边），1:1 跟手滑动、边缘橡皮筋阻力、随拖动速度水平拉长/纵向微扁，
 *   松手保留手势初速度以欠阻尼弹簧回弹吸附到最近页签。
 * - 严守低内存基线：仅复用页面已有 `LayerBackdrop` + 两块 ~400x58dp 底栏局部缓冲，静止态不挂载透镜层。
 */
@Composable
fun GlassDockNav(
    tabs: List<String>,
    selectedIndex: Int,
    bottomInsetDp: Dp,
    onTabClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
    isDark: Boolean = moe.shizuku.manager.ui.theme.LocalIsDarkTheme.current,
    isBlackNightTheme: Boolean = moe.shizuku.manager.ui.theme.LocalAmoledTheme.current,
    grantedCount: Int = 0
) {
    if (tabs.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val clampedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)
    val latestOnTabClick by rememberUpdatedState(onTabClick)

    val dockShape = remember { RoundedCornerShape(GlassRadii.Pill) }
    val pillShape = remember { RoundedCornerShape(GlassRadii.Pill) }

    val dark = isDark || isBlackNightTheme
    val glassOn = LocalGlassEnabled.current
    val primaryColor = MaterialTheme.colorScheme.primary

    val frostedFill = when {
        isBlackNightTheme -> TitaniumBlack.Card.copy(alpha = 0.78f)
        dark -> TitaniumDark.BackgroundTop.copy(alpha = 0.76f)
        else -> Color.White.copy(alpha = 0.80f)
    }
    val restingPillFill = primaryColor.copy(alpha = if (dark) 0.22f else 0.14f)
    val restingPillBorder = fresnelBorderBrush(isDark = dark, accentColor = primaryColor)
    val dockBorderBrush = fresnelBorderBrush(isDark = dark)
    val sheenAlpha = if (dark) TitaniumDark.SheenAlpha else GlassLight.SheenAlpha

    val sharedSnapshot = SharedGlassBackdrop.snapshot()
    val actualBackdrop = backdrop
        ?: LocalBackdrop.current
        ?: sharedSnapshot.backdrop
        ?: rememberLayerBackdrop(blurRadius = 0.dp)

    // 仅 ~400x58dp 局部缓冲，供按住冒出的放大透镜实时采样底栏与 5 枚图标文字
    val dockSurfaceBackdrop = rememberLayerBackdrop(blurRadius = 0.dp)
    val dockTabsBackdrop = rememberLayerBackdrop(blurRadius = 0.dp)
    val combinedLensBackdrop = rememberCombinedBackdrop(
        actualBackdrop,
        dockSurfaceBackdrop,
        dockTabsBackdrop
    )

    var isPressingLens by remember { mutableStateOf(false) }
    var activeHoverIndex by remember { mutableIntStateOf(clampedIndex) }
    var smoothedVelocityPx by remember { mutableFloatStateOf(0f) }

    val lensAmount by animateFloatAsState(
        targetValue = if (isPressingLens) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "dockLensAmount"
    )

    val containerHeight = GLASS_DOCK_HEIGHT_DP + DOCK_VERTICAL_OVERFLOW * 2
    val containerBottomPadding = (12.dp - DOCK_VERTICAL_OVERFLOW + bottomInsetDp).coerceAtLeast(0.dp)

    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = 14.dp)
            .padding(bottom = containerBottomPadding)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .height(containerHeight),
        contentAlignment = Alignment.CenterStart
    ) {
        val innerWidthDp = (maxWidth - DOCK_HORIZONTAL_PADDING * 2).coerceAtLeast(100.dp)
        val slotWidthDp = innerWidthDp / tabs.size
        val restingPillWidthDp = (slotWidthDp - 6.dp).coerceAtLeast(44.dp)
        val expandedLensWidthDp = (slotWidthDp + 22.dp).coerceAtMost(98.dp)

        val paddingPx = with(density) { DOCK_HORIZONTAL_PADDING.toPx() }
        val slotWidthPx = with(density) { slotWidthDp.toPx() }
        val restingPillWidthPx = with(density) { restingPillWidthDp.toPx() }
        val maxPullPx = with(density) { DOCK_RUBBER_MAX_PULL.toPx() }
        val minCenterPx = paddingPx + slotWidthPx * 0.5f
        val maxCenterPx = paddingPx + slotWidthPx * (tabs.size - 0.5f)

        fun slotCenterPx(index: Int): Float = paddingPx + slotWidthPx * (index + 0.5f)

        val pillCenterX = remember { Animatable(slotCenterPx(clampedIndex)) }

        LaunchedEffect(clampedIndex, slotWidthPx) {
            if (!isPressingLens) {
                activeHoverIndex = clampedIndex
                pillCenterX.animateTo(
                    targetValue = slotCenterPx(clampedIndex),
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f)
                )
            }
        }

        val displaySelectedIndex = if (isPressingLens) activeHoverIndex else clampedIndex

        // 1. 底部 58dp 悬浮液态玻璃主条（含手势检测：轻点切换 / 按住或拖动冒出透镜）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(GLASS_DOCK_HEIGHT_DP)
                .align(Alignment.Center)
                .shadow(
                    elevation = 16.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = if (dark) 0.48f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (dark) 0.48f else 0.14f)
                )
                .drawBackdrop(
                    backdrop = actualBackdrop,
                    shape = { dockShape },
                    effects = {
                        if (glassOn) {
                            blur(GlassRadii.OverlayBlur.toPx())
                            lens(16.dp.toPx(), 12.dp.toPx())
                        }
                    },
                    highlight = {
                        Highlight(
                            width = 0.85.dp,
                            alpha = if (dark) 0.55f else 0.80f,
                            style = HighlightStyle.Default(angle = 45f, falloff = 1.2f)
                        )
                    },
                    shadow = null,
                    exportedBackdrop = dockSurfaceBackdrop,
                    onDrawSurface = { drawRect(color = frostedFill) }
                )
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = sheenAlpha),
                        0.55f to Color.Transparent
                    )
                )
                .border(1.dp, dockBorderBrush, dockShape)
                .pointerInput(tabs.size, slotWidthPx, paddingPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val touchSlop = viewConfiguration.touchSlop
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        var dragged = false
                        var lensActivated = false
                        var currentX = startX
                        var lastHapticSlot = nearestDockSlot(startX, paddingPx, slotWidthPx, tabs.size)

                        val holdJob = scope.launch {
                            delay(LENS_HOLD_DELAY_MS)
                            lensActivated = true
                            isPressingLens = true
                            val targetSlot = nearestDockSlot(currentX, paddingPx, slotWidthPx, tabs.size)
                            activeHoverIndex = targetSlot
                            lastHapticSlot = targetSlot
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            pillCenterX.snapTo(
                                rubberBandClamp(currentX, minCenterPx, maxCenterPx, maxPullPx)
                            )
                        }

                        var cancelled = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    currentX = change.position.x
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    break
                                }
                                val dx = change.position.x - startX
                                currentX = change.position.x
                                velocityTracker.addPosition(change.uptimeMillis, change.position)

                                if (!dragged && abs(dx) > touchSlop) {
                                    dragged = true
                                    holdJob.cancel()
                                    if (!lensActivated) {
                                        lensActivated = true
                                        isPressingLens = true
                                    }
                                }

                                if (lensActivated) {
                                    val delta = change.positionChange()
                                    if (delta.x != 0f || dragged) {
                                        change.consume()
                                    }
                                    val clampedX = rubberBandClamp(currentX, minCenterPx, maxCenterPx, maxPullPx)
                                    val instantV = velocityTracker.calculateVelocity().x
                                    smoothedVelocityPx = smoothedVelocityPx * 0.65f + instantV * 0.35f

                                    val hoverSlot = nearestDockSlot(clampedX, paddingPx, slotWidthPx, tabs.size)
                                    if (hoverSlot != lastHapticSlot) {
                                        lastHapticSlot = hoverSlot
                                        activeHoverIndex = hoverSlot
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    scope.launch { pillCenterX.snapTo(clampedX) }
                                }
                            }
                        } catch (_: Throwable) {
                            cancelled = true
                        } finally {
                            holdJob.cancel()
                        }

                        val finalSlot = nearestDockSlot(
                            if (lensActivated) pillCenterX.value else currentX,
                            paddingPx,
                            slotWidthPx,
                            tabs.size
                        )
                        val releaseVx = if (lensActivated && !cancelled) {
                            velocityTracker.calculateVelocity().x.coerceIn(-4500f, 4500f)
                        } else {
                            0f
                        }

                        isPressingLens = false
                        smoothedVelocityPx = 0f
                        activeHoverIndex = finalSlot

                        if (!cancelled) {
                            if (!lensActivated) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnTabClick(finalSlot)
                        }

                        scope.launch {
                            pillCenterX.animateTo(
                                targetValue = slotCenterPx(finalSlot),
                                animationSpec = if (lensActivated) {
                                    spring(dampingRatio = 0.56f, stiffness = 280f)
                                } else {
                                    spring(dampingRatio = 0.72f, stiffness = 480f)
                                },
                                initialVelocity = releaseVx * 0.55f
                            )
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // 1a. 静止态选中磨砂胶囊（透镜冒出时平滑淡出，避免与透镜叠影）
            val restingAlpha = (1f - lensAmount * 1.5f).coerceIn(0f, 1f)
            if (restingAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = pillCenterX.value - restingPillWidthPx / 2f
                            alpha = restingAlpha
                        }
                        .width(restingPillWidthDp)
                        .height(DOCK_PILL_HEIGHT)
                        .clip(pillShape)
                        .background(restingPillFill)
                        .border(1.dp, restingPillBorder, pillShape)
                )
            }

            // 1b. 5 个页签（图标 + 文字），录制进局部 dockTabsBackdrop 供透镜实时放大折射
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(
                        dockTabsBackdrop,
                        contentKey = Triple(displaySelectedIndex, grantedCount, dark)
                    )
                    .padding(horizontal = DOCK_HORIZONTAL_PADDING),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, label ->
                    DockTabItem(
                        iconRes = dockTabIconRes(index),
                        label = label,
                        badgeCount = if (index == 1) grantedCount else 0,
                        selected = index == displaySelectedIndex,
                        isDark = dark,
                        primaryColor = primaryColor
                    )
                }
            }
        }

        // 2. 按住 / 拖动冒出的液态玻璃放大透镜（上下凸出底栏，静止态完全不挂载，零闲置开销）
        if (lensAmount > 0.01f) {
            val currentWidthDp = restingPillWidthDp + (expandedLensWidthDp - restingPillWidthDp) * lensAmount
            val currentHeightDp = DOCK_PILL_HEIGHT + (DOCK_LENS_HEIGHT - DOCK_PILL_HEIGHT) * lensAmount
            val currentWidthPx = with(density) { currentWidthDp.toPx() }
            val stretch = liquidVelocityStretch(smoothedVelocityPx, lensAmount)

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer {
                        translationX = pillCenterX.value - currentWidthPx / 2f
                        scaleX = 1f + stretch
                        scaleY = 1f - stretch * 0.42f
                        alpha = (lensAmount * 2.2f).coerceIn(0f, 1f)
                    }
                    .width(currentWidthDp)
                    .height(currentHeightDp)
                    .drawBackdrop(
                        backdrop = combinedLensBackdrop,
                        shape = { pillShape },
                        effects = {
                            if (glassOn) {
                                lens(
                                    refractionHeight = (20.dp.toPx() * lensAmount).coerceAtLeast(1f),
                                    refractionAmount = 24.dp.toPx() * lensAmount,
                                    depthEffect = true,
                                    chromaticAberration = true
                                )
                            }
                        },
                        highlight = {
                            Highlight(
                                width = 1.25.dp,
                                alpha = 0.92f * lensAmount,
                                style = HighlightStyle.Default(angle = 45f, falloff = 1.15f)
                            )
                        },
                        shadow = {
                            Shadow(
                                radius = 16.dp,
                                color = Color.Black.copy(alpha = (if (dark) 0.36f else 0.16f) * lensAmount)
                            )
                        },
                        onDrawBackdrop = { drawBackdrop ->
                            val mag = 1f + LENS_MAGNIFICATION_DELTA * lensAmount
                            scale(scaleX = mag, scaleY = mag, pivot = center) {
                                drawBackdrop()
                            }
                        },
                        onDrawSurface = {
                            drawRect(
                                Color.White.copy(
                                    alpha = (if (dark) 0.05f else 0.10f) * lensAmount
                                )
                            )
                        }
                    )
            )
        }
    }
}

@Composable
private fun RowScope.DockTabItem(
    @DrawableRes iconRes: Int,
    label: String,
    badgeCount: Int,
    selected: Boolean,
    isDark: Boolean,
    primaryColor: Color
) {
    val contentColor by animateColorAsState(
        targetValue = when {
            selected -> primaryColor
            isDark -> Color(0xFF94A3B8)
            else -> Color(0xFF64748B)
        },
        animationSpec = tween(durationMillis = 160),
        label = "dockTabColor"
    )
    val itemScale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "dockTabScale"
    )

    Column(
        modifier = Modifier
            .weight(1f)
            .height(DOCK_PILL_HEIGHT)
            .graphicsLayer {
                scaleX = itemScale
                scaleY = itemScale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 9.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(primaryColor)
                        .padding(horizontal = 4.dp, vertical = 0.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        fontSize = 8.5.sp,
                        lineHeight = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
