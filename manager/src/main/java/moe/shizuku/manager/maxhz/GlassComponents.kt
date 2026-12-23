package moe.shizuku.manager.maxhz

import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.withTimeoutOrNull
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun GlassCard(
    modifier: Modifier = Modifier.fillMaxWidth(),
    isDark: Boolean = LocalIsDarkTheme.current,
    isBlackNightTheme: Boolean = LocalAmoledTheme.current,
    cornerRadius: Dp = GlassRadii.Card,
    tintColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val dark = isDark || isBlackNightTheme
    val cardBgColor = when {
        tintColor != null -> tintColor.copy(alpha = if (dark) 0.25f else 0.15f)
        isBlackNightTheme -> TitaniumBlack.Card
        dark -> TitaniumDark.Card
        else -> GlassLight.Card
    }
    val cardShape = RoundedCornerShape(cornerRadius)
    val hairline = if (dark) TitaniumDark.Hairline else GlassLight.Hairline
    val sheenAlpha = if (dark) TitaniumDark.SheenAlpha else GlassLight.SheenAlpha

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else {
                    Modifier
                }
            ),
        shape = cardShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, fresnelBorderBrush(dark, tintColor)),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBgColor)
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = sheenAlpha),
                        0.5f to Color.Transparent
                    )
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

/**
 * 135° 菲涅尔高光细边（零 GraphicsLayer / 零 RuntimeShader 的纯 Brush）：
 * 左上镜面高光 → 中段细线 → 右下弱反光。
 */
internal fun fresnelBorderBrush(isDark: Boolean, accentColor: Color? = null): Brush {
    val highlight = accentColor?.copy(alpha = if (isDark) 0.60f else 0.50f)
        ?: Color.White.copy(alpha = if (isDark) 0.34f else 0.95f)
    val mid = Color.White.copy(alpha = if (isDark) 0.10f else 0.55f)
    val counter = Color.White.copy(alpha = if (isDark) 0.18f else 0.75f)
    return Brush.linearGradient(
        0f to highlight,
        0.45f to mid,
        1f to counter,
        start = Offset.Zero,
        end = Offset.Infinite
    )
}

/**
 * 带真实 AGSL 边缘折射 + 45° 菲涅尔高光的顶部主卡（每屏至多 1 张，禁止用于 LazyColumn 列表行）。
 * 采样源为零 GraphicsLayer 的 CanvasBackdrop，不递归采样页面 LayerBackdrop。
 */
@Composable
fun RefractiveGlassCard(
    modifier: Modifier = Modifier.fillMaxWidth(),
    isDark: Boolean = LocalIsDarkTheme.current,
    isBlackNightTheme: Boolean = LocalAmoledTheme.current,
    cornerRadius: Dp = GlassRadii.Card,
    tintColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = isDark || isBlackNightTheme
    val cardBgColor = when {
        tintColor != null -> tintColor.copy(alpha = if (dark) 0.25f else 0.15f)
        isBlackNightTheme -> TitaniumBlack.Card
        dark -> TitaniumDark.Card
        else -> GlassLight.Card
    }
    val sheenAlpha = if (dark) TitaniumDark.SheenAlpha else GlassLight.SheenAlpha
    val cardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val accent = tintColor ?: MaterialTheme.colorScheme.primary
    val ambientDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
        remember(dark, accent) {
            {
                drawRect(
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.10f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.04f)
                        )
                    )
                )
            }
        }
    val backdrop = rememberCanvasBackdrop(ambientDraw)
    val glassOn = LocalGlassEnabled.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBackdrop(
                backdrop = backdrop,
                shape = { cardShape },
                effects = {
                    if (glassOn) {
                        lens(
                            refractionHeight = 14.dp.toPx(),
                            refractionAmount = 12.dp.toPx(),
                            depthEffect = false,
                            chromaticAberration = false
                        )
                    }
                },
                highlight = {
                    Highlight(
                        width = 1.dp,
                        style = HighlightStyle.Default(angle = 45f, falloff = 1.25f)
                    )
                },
                shadow = null,
                onDrawSurface = {
                    drawRect(cardBgColor)
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = sheenAlpha),
                            0.5f to Color.Transparent
                        )
                    )
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

sealed interface GlassButtonStyle {
    data object Regular : GlassButtonStyle
    data class Prominent(val tint: Color = Color.Unspecified) : GlassButtonStyle {
        companion object : GlassButtonStyle
    }
    data object Danger : GlassButtonStyle
}

@Composable
fun GlassPillButton(
    text: String,
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current,
    isDanger: Boolean = false,
    style: GlassButtonStyle = if (isDanger) GlassButtonStyle.Danger else GlassButtonStyle.Regular,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val pillShape = RoundedCornerShape(GlassRadii.Pill)
    val defaultProminentTint = MaterialTheme.colorScheme.primary
    val prominentTint = when (style) {
        is GlassButtonStyle.Prominent -> if (style.tint != Color.Unspecified) style.tint else defaultProminentTint
        GlassButtonStyle.Prominent.Companion -> defaultProminentTint
        else -> null
    }
    val bgBrush = when {
        prominentTint != null -> {
            val alphaScale = if (enabled) 1f else 0.45f
            val tonal = prominentTint.copy(alpha = (if (isDark) 0.62f else 0.92f) * alphaScale)
            Brush.verticalGradient(listOf(tonal, tonal))
        }
        style is GlassButtonStyle.Danger -> {
            val dangerFill = if (isDark) Color(0x38EF4444) else Color(0x22DC2626)
            Brush.verticalGradient(listOf(dangerFill, dangerFill))
        }
        else -> {
            val regularFill = if (isDark) Color(0x28FFFFFF) else Color(0x99FFFFFF)
            Brush.verticalGradient(listOf(regularFill, regularFill))
        }
    }
    val borderBrush: Brush = when {
        prominentTint != null -> fresnelBorderBrush(isDark, prominentTint)
        style is GlassButtonStyle.Danger -> SolidColor(if (isDark) Color(0x66F87171) else Color(0x55DC2626))
        else -> fresnelBorderBrush(isDark)
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 550f),
        label = "pillPress"
    )
    val textColor = when {
        prominentTint != null -> Color.White.copy(alpha = if (enabled) 1f else 0.55f)
        style is GlassButtonStyle.Danger -> if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
        else -> (if (isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B)).copy(alpha = if (enabled) 1f else 0.50f)
    }
    val sheenAlpha = if (isDark) 0.08f else 0.22f

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .defaultMinSize(minHeight = 42.dp)
            .clip(pillShape)
            .background(bgBrush)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = sheenAlpha),
                    0.6f to Color.Transparent
                )
            )
            .border(1.dp, borderBrush, pillShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

fun Modifier.onLongPressToggle(
    haptic: HapticFeedback,
    onLongPress: () -> Unit
): Modifier = this.pointerInput(onLongPress) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
        val touchSlop = viewConfiguration.touchSlop
        val startPos = down.position

        val releasedOrMoved = withTimeoutOrNull(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                if (!change.pressed) return@withTimeoutOrNull true
                if ((change.position - startPos).getDistance() > touchSlop) return@withTimeoutOrNull true
            }
        }

        if (releasedOrMoved == null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongPress()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
        }
    }
}

@Composable
fun GroupHeaderWithToggle(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current,
    primaryColor: Color = MaterialTheme.colorScheme.primary
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        val pillBg = if (expanded) {
            if (isDark) primaryColor.copy(alpha = 0.22f) else primaryColor.copy(alpha = 0.14f)
        } else {
            Color.Transparent
        }
        val pillFg = if (expanded) {
            primaryColor
        } else {
            MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.85f)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(pillBg)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggle()
                }
                .padding(horizontal = 8.dp, vertical = 2.5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(
                    if (expanded) moe.shizuku.manager.R.string.glass_hide_details
                    else moe.shizuku.manager.R.string.glass_show_details
                ),
                fontSize = 11.5.sp,
                fontWeight = if (expanded) FontWeight.SemiBold else FontWeight.Medium,
                color = pillFg
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    isDark: Boolean = LocalIsDarkTheme.current,
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    expanded: Boolean = false,
    onToggle: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var localToggled by remember(expanded) { mutableStateOf(false) }
    val showSubtitle = expanded xor localToggled

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onLongPressToggle(haptic) {
                if (onToggle != null) onToggle() else localToggled = !localToggled
            }
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                val pillBg = if (showSubtitle) {
                    if (isDark) primaryColor.copy(alpha = 0.22f) else primaryColor.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                }
                val pillFg = if (showSubtitle) {
                    primaryColor
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.85f)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pillBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (onToggle != null) onToggle() else localToggled = !localToggled
                        }
                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (showSubtitle) moe.shizuku.manager.R.string.glass_hide_details
                            else moe.shizuku.manager.R.string.glass_show_details
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = if (showSubtitle) FontWeight.SemiBold else FontWeight.Medium,
                        color = pillFg
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showSubtitle && subtitle != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable {
                            if (onToggle != null) onToggle() else localToggled = !localToggled
                        }
                )
            }
        }
    }
}

@Composable
fun MiuixRowIcon(
    icon: Painter,
    iconTint: Color,
    isDark: Boolean = LocalIsDarkTheme.current
) {
    Box(
        modifier = Modifier
            .padding(end = 12.dp)
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(iconTint.copy(alpha = if (isDark) 0.18f else 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconTint),
            modifier = Modifier.size(18.dp),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
fun MiuixVectorRowIcon(
    icon: ImageVector,
    iconTint: Color,
    isDark: Boolean = LocalIsDarkTheme.current
) {
    Box(
        modifier = Modifier
            .padding(end = 12.dp)
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(iconTint.copy(alpha = if (isDark) 0.18f else 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun SwitchItemRow(
    icon: Painter,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isDark: Boolean = LocalIsDarkTheme.current,
    enabled: Boolean = true,
    badgeText: String? = null,
    groupExpanded: Boolean = false,
    onRowClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var rowToggled by remember(groupExpanded) { mutableStateOf(false) }
    val showSubtitle = groupExpanded xor rowToggled
    val effectiveSummary = if (showSubtitle && subtitle.isNotBlank()) subtitle else null
    val rowPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onLongPressToggle(haptic) { rowToggled = !rowToggled }
    ) {
        if (onRowClick == null && badgeText == null) {
            SwitchPreference(
                title = title,
                summary = effectiveSummary,
                checked = checked,
                enabled = enabled,
                insideMargin = rowPadding,
                onCheckedChange = onCheckedChange,
                startAction = {
                    MiuixRowIcon(icon = icon, iconTint = iconTint, isDark = isDark)
                }
            )
        } else {
            BasicComponent(
                title = title,
                summary = effectiveSummary,
                enabled = enabled,
                insideMargin = rowPadding,
                onClick = {
                    if (onRowClick != null) onRowClick() else onCheckedChange(!checked)
                },
                startAction = {
                    MiuixRowIcon(icon = icon, iconTint = iconTint, isDark = isDark)
                },
                endActions = {
                    if (badgeText != null) {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(iconTint.copy(alpha = if (isDark) 0.18f else 0.12f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badgeText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = iconTint
                            )
                        }
                    }
                    Switch(
                        checked = checked,
                        enabled = enabled,
                        onCheckedChange = onCheckedChange
                    )
                }
            )
        }
    }
}

@Composable
fun AdbActionRow(
    icon: Painter,
    iconTint: Color,
    title: String,
    subtitle: String,
    isDark: Boolean = LocalIsDarkTheme.current,
    enabled: Boolean = true,
    badgeText: String? = null,
    badgeColor: Color? = null,
    groupExpanded: Boolean = false,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var rowToggled by remember(groupExpanded) { mutableStateOf(false) }
    val showSubtitle = groupExpanded xor rowToggled
    val effectiveSummary = if (showSubtitle && subtitle.isNotBlank()) subtitle else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onLongPressToggle(haptic) { rowToggled = !rowToggled }
    ) {
        ArrowPreference(
            title = title,
            summary = effectiveSummary,
            enabled = enabled,
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
            onClick = onClick,
            startAction = {
                MiuixRowIcon(icon = icon, iconTint = iconTint, isDark = isDark)
            },
            endActions = {
                if (badgeText != null) {
                    val accent = badgeColor ?: iconTint
                    Text(
                        text = badgeText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        )
    }
}

@Composable
fun StatusTile(
    label: String,
    value: String,
    isAccent: Boolean,
    ok: Boolean,
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current,
    primaryColor: Color = MaterialTheme.colorScheme.primary
) {
    val tileShape = RoundedCornerShape(12.dp)
    val tileBgColor = when {
        isAccent && ok -> if (isDark) primaryColor.copy(alpha = 0.22f) else primaryColor.copy(alpha = 0.12f)
        isDark -> Color(0x33384850)
        else -> Color(0x66FFFFFF)
    }
    val tileBorder = when {
        isAccent && ok -> if (isDark) primaryColor.copy(alpha = 0.40f) else primaryColor.copy(alpha = 0.25f)
        isDark -> TitaniumDark.Hairline
        else -> GlassLight.Hairline
    }
    val valueColor = when {
        isAccent && ok -> primaryColor
        else -> MiuixTheme.colorScheme.onSurface
    }

    Column(
        modifier
            .clip(tileShape)
            .background(tileBgColor)
            .border(
                1.dp,
                if (isAccent && ok) SolidColor(tileBorder) else fresnelBorderBrush(isDark),
                tileShape
            )
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
fun GlassDivider(
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current || LocalAmoledTheme.current
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(if (isDark) TitaniumDark.Hairline else Color(0x18000000))
    )
}

@Composable
fun GlassFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current || LocalAmoledTheme.current,
    primaryColor: Color = MaterialTheme.colorScheme.primary
) {
    val haptic = LocalHapticFeedback.current
    val chipShape = RoundedCornerShape(12.dp)
    val bgColor = if (selected) {
        primaryColor.copy(alpha = if (isDark) 0.24f else 0.14f)
    } else {
        if (isDark) Color(0x1EFFFFFF) else Color(0x73FFFFFF)
    }
    val borderColor = if (selected) {
        primaryColor.copy(alpha = if (isDark) 0.52f else 0.34f)
    } else {
        if (isDark) TitaniumDark.Hairline else GlassLight.Hairline
    }
    val textColor = if (selected) primaryColor else MiuixTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .clip(chipShape)
            .background(bgColor)
            .border(1.dp, borderColor, chipShape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
fun GlassOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    isDark: Boolean = LocalIsDarkTheme.current || LocalAmoledTheme.current,
    primaryColor: Color = MaterialTheme.colorScheme.primary
) {
    val containerColor = if (isDark) Color(0x14FFFFFF) else Color(0x66FFFFFF)
    val unfocusedBorder = if (isDark) TitaniumDark.Hairline else Color(0x260F172A)
    val textColor = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val hintColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText,
        isError = isError,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = textColor,
            unfocusedTextColor = textColor,
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            errorContainerColor = containerColor,
            focusedBorderColor = primaryColor,
            unfocusedBorderColor = unfocusedBorder,
            focusedLabelColor = primaryColor,
            unfocusedLabelColor = hintColor,
            focusedPlaceholderColor = hintColor,
            unfocusedPlaceholderColor = hintColor,
            focusedLeadingIconColor = primaryColor,
            unfocusedLeadingIconColor = hintColor,
            focusedTrailingIconColor = hintColor,
            unfocusedTrailingIconColor = hintColor,
            cursorColor = primaryColor
        )
    )
}

@Composable
fun GlassDialogSurface(
    title: String? = null,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    window: Window? = (LocalView.current.parent as? DialogWindowProvider)?.window,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val isBlackNight = LocalAmoledTheme.current
    val effectiveDark = isDark || isBlackNight
    val density = LocalDensity.current
    val blurBehindPx = remember(density) { with(density) { GlassRadii.OverlayBlur.roundToPx() } }

    val dialogBgColor = when {
        isBlackNight -> TitaniumBlack.DialogBg
        effectiveDark -> TitaniumDark.DialogBg
        else -> GlassLight.DialogBg
    }
    val dialogStrokeColor = if (effectiveDark) TitaniumDark.Edge else GlassLight.DialogHairline
    val sheenAlpha = if (effectiveDark) 0.06f else 0.14f
    val dialogShape = RoundedCornerShape(GlassRadii.GlassDialog)

    SideEffect {
        window?.let { win ->
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            win.setDimAmount(GLASS_DIALOG_SCRIM_ALPHA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                win.attributes = win.attributes.apply {
                    blurBehindRadius = blurBehindPx
                }
            }
        }
    }

    val maxDialogHeightDp = (LocalConfiguration.current.screenHeightDp * 0.76f).coerceAtLeast(300f).dp
    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .wrapContentHeight()
                .heightIn(max = maxDialogHeightDp)
                .clip(dialogShape)
                .shadow(
                    elevation = 24.dp,
                    shape = dialogShape,
                    ambientColor = Color.Black.copy(alpha = if (effectiveDark) 0.55f else 0.18f),
                    spotColor = Color.Black.copy(alpha = if (effectiveDark) 0.55f else 0.18f)
                ),
            shape = dialogShape,
            color = dialogBgColor,
            border = BorderStroke(1.dp, fresnelBorderBrush(effectiveDark))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = sheenAlpha),
                            0.45f to Color.Transparent
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (title != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = title,
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (effectiveDark) Color(0xFFF1F5F9) else Color(0xFF0F172A),
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (effectiveDark) Color(0x26FFFFFF) else Color(0x14000000))
                                    .border(0.8.dp, if (effectiveDark) TitaniumDark.Hairline else GlassLight.Hairline, CircleShape)
                                    .clickable { onDismissRequest() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "✕",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (effectiveDark) Color(0xFFCBD5E1) else Color(0xFF475569)
                                )
                            }
                        }
                        GlassDivider(isDark = effectiveDark)
                    }
                    if (summary != null) {
                        Text(
                            text = summary,
                            fontSize = 12.5.sp,
                            color = if (effectiveDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                            lineHeight = 17.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun CenteredAppDialog(
    show: Boolean,
    title: String? = null,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!show) return

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        GlassDialogSurface(
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            content = content
        )
    }
}
