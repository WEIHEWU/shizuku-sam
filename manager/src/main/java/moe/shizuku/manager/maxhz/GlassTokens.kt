package moe.shizuku.manager.maxhz

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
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
    content: @Composable () -> Unit
) {
    if (overlay == null) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
        }
        return
    }
    val backdrop = rememberLayerBackdrop(blurRadius = 0.dp)
    val themeKey = ThemeState.version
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
