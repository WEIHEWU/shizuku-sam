package moe.shizuku.manager.maxhz

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens

val GLASS_DOCK_HEIGHT_DP = 58.dp
val GLASS_DOCK_CLEARANCE_DP = 88.dp

private val DOCK_HORIZONTAL_PADDING = 6.dp
private val DOCK_PILL_HEIGHT = 46.dp

/**
 * 5 栏液态玻璃底部悬浮 Dock 导航栏：
 * 结合 Kyant Backdrop 实时高斯模糊 + 光学透镜折射、双发丝玻璃边框、
 * 横向多层透明度渐变滑动胶囊指示器与触感反馈。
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
    val clampedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)
    val dockShape = remember { RoundedCornerShape(GlassRadii.Pill) }
    val pillShape = remember { RoundedCornerShape(GlassRadii.Pill) }

    val dark = isDark || isBlackNightTheme
    val glassOn = LocalGlassEnabled.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val pillGradientBrush = Brush.horizontalGradient(
        colors = listOf(
            primaryColor.copy(alpha = 0.35f),
            primaryColor.copy(alpha = 0.60f),
            primaryColor.copy(alpha = 0.82f),
            primaryColor.copy(alpha = 0.62f)
        )
    )
    val pillBorderColor = if (dark) Color(0x59FFFFFF) else Color(0xCCFFFFFF)

    val frostedFill = when {
        isBlackNightTheme -> TitaniumBlack.Card.copy(alpha = 0.82f)
        dark -> TitaniumDark.BackgroundTop.copy(alpha = 0.82f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val outerBorder = if (dark) TitaniumDark.Hairline else GlassLight.Hairline
    val innerBorder = if (dark) Color.Transparent else GlassLight.Hairline
    val sheenAlpha = if (dark) TitaniumDark.SheenAlpha else GlassLight.SheenAlpha
    val sharedSnapshot = SharedGlassBackdrop.snapshot()
    val actualBackdrop = backdrop
        ?: LocalBackdrop.current
        ?: sharedSnapshot.backdrop
        ?: rememberLayerBackdrop(blurRadius = 0.dp)

    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = 14.dp)
            .padding(bottom = 12.dp + bottomInsetDp)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .height(GLASS_DOCK_HEIGHT_DP)
            .shadow(
                elevation = 16.dp,
                shape = dockShape,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.50f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.50f else 0.14f)
            )
            .drawBackdrop(
                backdrop = actualBackdrop,
                shape = { dockShape },
                effects = {
                    if (glassOn) {
                        blur(GlassRadii.OverlayBlur.toPx())
                        lens(28.dp.toPx(), 28.dp.toPx())
                    }
                },
                highlight = null,
                shadow = null,
                onDrawSurface = { drawRect(color = frostedFill) }
            )
            .clip(dockShape)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = sheenAlpha),
                    0.5f to Color.Transparent
                )
            )
            .border(1.dp, outerBorder, dockShape)
            .then(
                if (!dark) Modifier
                    .padding(1.dp)
                    .border(1.dp, innerBorder, dockShape)
                else Modifier
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val innerWidthDp = (maxWidth - DOCK_HORIZONTAL_PADDING * 2).coerceAtLeast(100.dp)
        val slotWidthDp = innerWidthDp / tabs.size
        val pillWidthDp = (slotWidthDp - 2.dp).coerceAtLeast(44.dp)
        val targetXPx = with(density) {
            (DOCK_HORIZONTAL_PADDING + slotWidthDp * clampedIndex + (slotWidthDp - pillWidthDp) / 2f).toPx()
        }

        val animatedPillX by animateFloatAsState(
            targetValue = targetXPx,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 650f),
            label = "dockPillX"
        )

        // 1. 滑动液态玻璃胶囊指示器
        Box(
            Modifier
                .graphicsLayer { translationX = animatedPillX }
                .width(pillWidthDp)
                .height(DOCK_PILL_HEIGHT)
                .clip(pillShape)
                .background(pillGradientBrush)
                .border(1.dp, pillBorderColor, pillShape)
        )

        // 2. 5 个页签文字按钮
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = DOCK_HORIZONTAL_PADDING),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, label ->
                val displayLabel = if (index == 1 && grantedCount > 0) "$label($grantedCount)" else label
                DockTabButton(
                    label = displayLabel,
                    selected = index == clampedIndex,
                    isDark = dark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTabClick(index)
                    }
                )
            }
        }
    }
}

@Composable
private fun RowScope.DockTabButton(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val textColor by animateColorAsState(
        targetValue = when {
            selected -> Color.White
            isDark -> Color(0xFF94A3B8)
            else -> Color(0xFF64748B)
        },
        animationSpec = tween(durationMillis = 150),
        label = "dockTabText"
    )

    Box(
        Modifier
            .weight(1f)
            .height(DOCK_PILL_HEIGHT)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
