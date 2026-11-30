package moe.shizuku.manager.ui.watch

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

object WatchColors {
    val Black = Color(0xFF000000)
    val Card = Color(0xFF1C1F24)
    val CardDim = Color(0xFF14171B)
    val Emerald = Color(0xFF059669)
    val Amber = Color(0xFFD97706)
    val Error = Color(0xFFDC2626)
    val OnSurface = Color(0xFFFFFFFF)
    val OnSurfaceVariant = Color(0xFFB4BAC4)
}

private val WatchMaterialColors = Colors(
    primary = WatchColors.Emerald,
    primaryVariant = Color(0xFF047857),
    secondary = WatchColors.Amber,
    secondaryVariant = Color(0xFFB45309),
    background = WatchColors.Black,
    surface = WatchColors.Card,
    error = WatchColors.Error,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = WatchColors.OnSurface,
    onSurface = WatchColors.OnSurface,
    onSurfaceVariant = WatchColors.OnSurfaceVariant,
    onError = Color.White
)

@Composable
fun WatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = WatchMaterialColors,
        content = content
    )
}
