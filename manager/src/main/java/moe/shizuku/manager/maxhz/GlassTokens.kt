package moe.shizuku.manager.maxhz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import moe.shizuku.manager.ui.theme.ThemeState

/**
 * Glass / "Titanium" 设计规范 Token — 移植自 shizuku-sam / SamsungRootKit 液态玻璃架构。
 */
object GlassRadii {
    val Card: Dp = 20.dp
    val Dialog: Dp = 24.dp
    val GlassDialog: Dp = 28.dp
    val OverlayBlur: Dp = 28.dp
    val Pill: Dp = 999.dp
    val Chip: Dp = 28.dp
    val Button: Dp = 14.dp
}

const val GLASS_DIALOG_SCRIM_ALPHA: Float = 0.45f
val GlassDialogScrim: Color = Color.Black.copy(alpha = GLASS_DIALOG_SCRIM_ALPHA)

object TitaniumDark {
    val BackgroundTop = Color(0xFF161B22)
    val BackgroundMid = Color(0xFF12131F)
    val BackgroundBottom = Color(0xFF0D0E18)
    val Card = Color(0x2A384850)
    val CardInnerShadow = Color(0x0A000000)
    val Hairline = Color(0x26FFFFFF)
    val Edge = Color(0x33FFFFFF)
    val Accent = Color(0xFF10B981)
    val DialogBg = Color(0xE6161B22) // 0.90f 不透明度，压住底层文字轮廓
    val SheenAlpha = 0.04f
}

object TitaniumBlack {
    val Background = Color(0xFF000000)
    val Card = Color(0xFF161B22)
    val DialogBg = Color(0xE6161B22) // 0.90f 不透明度
    val Hairline = Color(0x26FFFFFF)
    val SheenAlpha = 0.04f
}

object GlassLight {
    val BackgroundTop = Color(0xFFF5F3EE)
    val BackgroundMid = Color(0xFFF0EDE6)
    val BackgroundBottom = Color(0xFFEDEAE2)
    val Card = Color(0x59FFFFFF)
    val Hairline = Color(0xCCFFFFFF)
    val DialogBg = Color(0xEBFFFDFB) // 0.92f 暖白不透明度，杜绝底层透字重影
    val DialogHairline = Color(0xFFFFFFFF)
    val Accent = Color(0xFF059669)
    val SheenAlpha = 0.10f
}

val LocalGlassEnabled = compositionLocalOf { true }

val LocalBackdrop = compositionLocalOf<LayerBackdrop?> { null }

@Composable
fun BackdropProvider(
    modifier: Modifier = Modifier,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    contentKey: Any? = Unit,
    content: @Composable () -> Unit
) {
    if (overlay == null) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
        }
        return
    }
    val backdrop = rememberLayerBackdrop(blurRadius = 0.dp)
    val themeVersion = ThemeState.version
    val themeKey = remember(themeVersion, contentKey) { Pair(themeVersion, contentKey) }
    PublishBackdrop(backdrop, contentKey = themeKey)
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop, contentKey = themeKey)
            ) {
                content()
            }
            overlay.invoke(this)
        }
    }
}

/**
 * 静态环境光晕（零动画、零离屏层）：为液态玻璃折射提供柔和的色彩底光。
 * 纯黑夜间主题直接跳过。
 */
@Composable
fun AmbientGlassAura(
    isDark: Boolean,
    isBlackNightTheme: Boolean,
    primaryColor: Color,
    modifier: Modifier = Modifier
) {
    if (isBlackNightTheme) return
    val primaryAlpha = if (isDark) 0.16f else 0.12f
    val secondary = if (isDark) Color(0xFF6366F1) else Color(0xFF38BDF8)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        drawRect(
            Brush.radialGradient(
                colors = listOf(primaryColor.copy(alpha = primaryAlpha), Color.Transparent),
                center = Offset(w * 0.15f, h * 0.08f),
                radius = w * 0.75f
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = 0.10f), Color.Transparent),
                center = Offset(w * 0.95f, h * 0.72f),
                radius = w * 0.8f
            )
        )
    }
}

fun glassBackgroundBrush(isDark: Boolean, isBlackNightTheme: Boolean = false): Brush {
    return when {
        isBlackNightTheme -> Brush.verticalGradient(
            listOf(Color.Black, Color.Black)
        )
        isDark -> Brush.verticalGradient(
            listOf(
                TitaniumDark.BackgroundTop,
                TitaniumDark.BackgroundMid,
                TitaniumDark.BackgroundBottom
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                GlassLight.BackgroundTop,
                GlassLight.BackgroundMid,
                GlassLight.BackgroundBottom
            )
        )
    }
}
