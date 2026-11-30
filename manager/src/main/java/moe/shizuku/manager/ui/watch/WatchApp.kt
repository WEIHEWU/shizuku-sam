package moe.shizuku.manager.ui.watch

import androidx.compose.runtime.Composable
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController

object WatchRoutes {
    const val HOME = "home"
    const val APPS = "apps"
    const val OPTIMIZE = "optimize"
    const val FREEZE = "freeze"
    const val BATTERY = "battery"
    const val SETTINGS = "settings"
}

@Composable
fun WatchApp() {
    WatchTheme {
        val navController = rememberSwipeDismissableNavController()
        val goHome: () -> Unit = {
            navController.popBackStack(WatchRoutes.HOME, inclusive = false)
        }

        SwipeDismissableNavHost(
            navController = navController,
            startDestination = WatchRoutes.HOME
        ) {
            composable(WatchRoutes.HOME) {
                WatchHomeScreen(navController = navController)
            }
            composable(WatchRoutes.APPS) {
                WatchAppsScreen(onGoHome = goHome)
            }
            composable(WatchRoutes.OPTIMIZE) {
                WatchOptimizeScreen(onGoHome = goHome)
            }
            composable(WatchRoutes.FREEZE) {
                WatchFreezeScreen(onGoHome = goHome)
            }
            composable(WatchRoutes.BATTERY) {
                WatchBatteryScreen()
            }
            composable(WatchRoutes.SETTINGS) {
                WatchSettingsScreen()
            }
        }
    }
}
