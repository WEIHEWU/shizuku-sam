package moe.shizuku.manager.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import com.materialkolor.Contrast
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import moe.shizuku.manager.ShizukuSettings

/** Shizuku Sam emerald green brand color, matching shizuku-sam. */
private val BrandColor = Color(0xFF059669)

/** The emerald seed used until the user chooses another accent. */
const val DEFAULT_ACCENT_COLOR = "#059669"

/** True while dark theme is active. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** True while the pure black (AMOLED) scheme is in use. */
val LocalAmoledTheme = staticCompositionLocalOf { false }

/** Bumped when a theme preference changes so the theme re-reads the prefs. */
object ThemeState {
    var version by mutableIntStateOf(0)
        private set

    fun refresh() {
        version++
    }
}

@Composable
fun ShizukuTheme(content: @Composable () -> Unit) {
    // Read the counter so theme changes recompose the tree.
    ThemeState.version

    val context = LocalContext.current
    val prefs = ShizukuSettings.getPreferences()

    val darkTheme = when (ShizukuSettings.getNightMode()) {
        AppCompatDelegate.MODE_NIGHT_NO -> false
        AppCompatDelegate.MODE_NIGHT_YES -> true
        else -> isSystemInDarkTheme()
    }

    // On by default: the system palette is the one another app can replace, and replacing it is
    // the whole point of ColorBlendr and the apps like it - they push an overlay that rewrites
    // the system's own colour roles, and a screen that reads those roles follows.
    val useSystemColor = prefs.getBoolean(ShizukuSettings.Keys.KEY_USE_SYSTEM_COLOR, true) &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val amoled = darkTheme && prefs.getBoolean(ShizukuSettings.Keys.KEY_BLACK_NIGHT_THEME, false)
    // The switch above can either black every surface or only the page behind the cards. The
    // second is what the appearance request asked for: a black page, with dialogs and menus
    // still reading as raised surfaces instead of disappearing into it.
    val amoledBackgroundOnly = amoled &&
        prefs.getBoolean(ShizukuSettings.Keys.KEY_AMOLED_BACKGROUND_ONLY, false)
    val highContrast = prefs.getBoolean(ShizukuSettings.Keys.KEY_HIGH_CONTRAST, false)
    val accentHex = prefs.getString(
        ShizukuSettings.Keys.KEY_ACCENT_COLOR,
        DEFAULT_ACCENT_COLOR
    ) ?: DEFAULT_ACCENT_COLOR
    val accentColor = remember(accentHex) { parseAccentColor(accentHex) }
    val paletteStyleName = prefs.getString(
        ShizukuSettings.Keys.KEY_PALETTE_STYLE,
        PaletteStyle.TonalSpot.name
    ) ?: PaletteStyle.TonalSpot.name
    val paletteStyle = remember(paletteStyleName) {
        runCatching { PaletteStyle.valueOf(paletteStyleName) }
            .getOrDefault(PaletteStyle.TonalSpot)
    }

    // The system's scheme taken whole, not re-derived from one of its colours.
    //
    // This was `seed = dynamicScheme(context).primary` fed back into material-kolor, which is a
    // Material 3 palette but not the one the system is showing: it regenerates from a single
    // seed and throws away the secondary, the tertiary, the neutral tones and every per-shade
    // override - exactly the parts a ColorBlendr theme sets. Reading the roles themselves is
    // what makes the app match the colours the user picked rather than merely resemble them.
    val baseScheme = if (useSystemColor) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        // The brand seed, for when the system palette is not wanted: a fixed seed avoids a
        // washed-out grey palette on a desaturated wallpaper.
        rememberDynamicColorScheme(
            seedColor = accentColor,
            isDark = darkTheme,
            // material-kolor's AMOLED option blacks every surface. Background-only asked for
            // the page black and the containers left alone, so only the full mode gets it.
            isAmoled = amoled && !amoledBackgroundOnly,
            style = paletteStyle,
            contrastLevel = if (highContrast) Contrast.High.value else Contrast.Default.value,
            specVersion = ColorSpec.SpecVersion.SPEC_2021,
        )
    }

    // The AMOLED switch only repaints the base surface roles, while the container
    // roles that the cards and the navigation bar actually use kept the standard
    // dark greys a black page with grey cards. Spread the black across every
    // surface role; row dividers keep the list readable without the card shape.
    val colorScheme = when {
        amoledBackgroundOnly -> baseScheme.copy(background = Color.Black)
        amoled -> baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceBright = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color.Black,
            surfaceContainerHigh = Color.Black,
            surfaceContainerHighest = Color.Black,
        )
        else -> baseScheme
    }.let { if (highContrast) it.withHighContrast(darkTheme) else it }

    // Match the status/navigation bar icons to the app's theme, not the system's;
    // otherwise a white in-app theme gets light icons on a white bar (invisible).
    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(darkTheme) {
            val window = view.context.findActivity()?.window ?: return@LaunchedEffect
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val primaryColor = colorScheme.primary
    val miuixColors = remember(darkTheme, useSystemColor, amoled, primaryColor, colorScheme) {
        if (darkTheme) {
            if (useSystemColor) {
                top.yukonga.miuix.kmp.theme.darkColorScheme(
                    primary = primaryColor,
                    primaryVariant = primaryColor,
                    surface = if (amoled) Color.Black else colorScheme.surface,
                    background = if (amoled) Color.Black else colorScheme.background,
                    surfaceContainer = if (amoled) Color(0xFF161B22) else colorScheme.surfaceContainer,
                    surfaceVariant = if (amoled) Color(0xFF161B22) else colorScheme.surfaceContainerHigh
                )
            } else {
                top.yukonga.miuix.kmp.theme.darkColorScheme(
                    primary = primaryColor,
                    primaryVariant = primaryColor,
                    surface = if (amoled) Color.Black else moe.shizuku.manager.maxhz.TitaniumDark.BackgroundTop,
                    background = if (amoled) Color.Black else moe.shizuku.manager.maxhz.TitaniumDark.BackgroundMid,
                    surfaceContainer = if (amoled) Color(0xFF161B22) else moe.shizuku.manager.maxhz.TitaniumDark.BackgroundTop,
                    surfaceVariant = if (amoled) Color(0xFF161B22) else moe.shizuku.manager.maxhz.TitaniumDark.BackgroundTop
                )
            }
        } else {
            if (useSystemColor) {
                top.yukonga.miuix.kmp.theme.lightColorScheme(
                    primary = primaryColor,
                    primaryVariant = primaryColor,
                    surface = colorScheme.surface,
                    background = colorScheme.background,
                    surfaceContainer = colorScheme.surfaceContainer,
                    surfaceVariant = colorScheme.surfaceContainerHigh
                )
            } else {
                top.yukonga.miuix.kmp.theme.lightColorScheme(
                    primary = primaryColor,
                    primaryVariant = primaryColor,
                    surface = moe.shizuku.manager.maxhz.GlassLight.BackgroundTop,
                    background = moe.shizuku.manager.maxhz.GlassLight.BackgroundMid,
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceVariant = Color(0xFFFFFFFF)
                )
            }
        }
    }

    val miuixTextStyles = remember {
        top.yukonga.miuix.kmp.theme.defaultTextStyles(
            main = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp)),
            paragraph = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(17.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
            body1 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(17.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
            body2 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(11.5f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(15.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
            button = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            footnote1 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)),
            footnote2 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(10.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
            headline1 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            headline2 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            subtitle = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(11.5f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
            title1 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(19f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
            title2 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(16.5f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
            title3 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
            title4 = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        )
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalAmoledTheme provides amoled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive()
        ) {
            top.yukonga.miuix.kmp.theme.MiuixTheme(
                colors = miuixColors,
                textStyles = miuixTextStyles,
                content = content
            )
        }
    }
}

/** The strongest text and outline roles, for the high contrast switch. */
private fun ColorScheme.withHighContrast(dark: Boolean): ColorScheme {
    val foreground = if (dark) Color.White else Color.Black
    return copy(
        onBackground = foreground,
        onSurface = foreground,
        onSurfaceVariant = if (dark) Color(0xFFE6E6E6) else Color(0xFF1A1A1A),
        outline = if (dark) Color(0xFFBDBDBD) else Color(0xFF3A3A3A),
        outlineVariant = if (dark) Color(0xFF8C8C8C) else Color(0xFF6B6B6B),
    )
}

/** The stored #RRGGBB accent, or the brand colour when it cannot be read. */
private fun parseAccentColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(BrandColor)

private fun Context.findActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return context as? Activity
}
