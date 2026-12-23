package moe.shizuku.manager.ui

import android.app.Activity
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.maxhz.AmbientGlassAura
import moe.shizuku.manager.maxhz.AppRulesScreen
import moe.shizuku.manager.maxhz.BackdropProvider
import moe.shizuku.manager.maxhz.GLASS_DOCK_CLEARANCE_DP
import moe.shizuku.manager.maxhz.GlassDockNav
import moe.shizuku.manager.maxhz.PerformanceHardwareScreen
import moe.shizuku.manager.maxhz.glassBackgroundBrush
import moe.shizuku.manager.ui.screen.AppsScreen
import moe.shizuku.manager.ui.screen.HomeScreen
import moe.shizuku.manager.ui.screen.SettingsScreen
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import moe.shizuku.manager.ui.theme.ShizukuTheme
import moe.shizuku.manager.update.AppUpdateDialog
import moe.shizuku.manager.update.AppUpdater
import moe.shizuku.manager.utils.ShizukuStateMachine

private val MaxContentWidth = 600.dp

private val tabLabels = listOf(
    R.string.tab_home,
    R.string.tab_apps,
    R.string.tab_hardware,
    R.string.tab_rules,
    R.string.tab_settings,
)

@Composable
fun ShizukuApp() {
    ShizukuTheme {
        val isDark = LocalIsDarkTheme.current
        val isAmoled = LocalAmoledTheme.current
        val bgBrush = glassBackgroundBrush(isDark = isDark, isBlackNightTheme = isAmoled)
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush),
            color = Color.Transparent
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
            ) {
                val pagerState = rememberPagerState(pageCount = { tabLabels.size })
                MainTabs(pagerState = pagerState)
            }
        }
    }
}

@Composable
private fun CenteredContent(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = MaxContentWidth)
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            content()
        }
    }
}

internal enum class BackAction { GO_HOME, EXIT, SHOW_HINT }

internal fun backAction(
    page: Int,
    lastBackAt: Long,
    now: Long,
    windowMs: Long = 2_000L
): BackAction = when {
    page != 0 -> BackAction.GO_HOME
    lastBackAt != 0L && now - lastBackAt in 0L..windowMs -> BackAction.EXIT
    else -> BackAction.SHOW_HINT
}

@Composable
private fun MainTabs(pagerState: PagerState) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = context as? Activity

    var lastBackAt by remember { mutableLongStateOf(0L) }

    LaunchedEffect(pagerState.settledPage) {
        lastBackAt = 0L
    }

    BackHandler {
        val now = SystemClock.elapsedRealtime()
        when (backAction(pagerState.currentPage, lastBackAt, now)) {
            BackAction.GO_HOME -> {
                lastBackAt = 0L
                scope.launch { pagerState.animateScrollToPage(0) }
            }
            BackAction.EXIT -> activity?.finish()
            BackAction.SHOW_HINT -> {
                lastBackAt = now
                Toast.makeText(context, R.string.toast_press_back_again, Toast.LENGTH_SHORT).show()
            }
        }
    }

    var pendingRelease by remember { mutableStateOf<AppUpdater.ReleaseInfo?>(null) }
    var grantedCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        delay(1500)
        if (AppUpdater.shouldPerformAutoCheck()) {
            AppUpdater.markAutoCheckPerformed()
            AppUpdater.checkForUpdate(context).onSuccess { release ->
                if (release != null) {
                    pendingRelease = release
                }
            }
        }
    }

    // 仅通过 Binder 查询授权整数标志位，不触发任何 loadLabel / loadIcon / .apk mmap
    DisposableEffect(Unit) {
        val refreshGrantedBadge: (ShizukuStateMachine.State) -> Unit = { state ->
            if (state != ShizukuStateMachine.State.RUNNING) {
                grantedCount = 0
            } else {
                scope.launch {
                    val count = withContext(Dispatchers.IO) {
                        val pkgs = runCatching {
                            AuthorizationManager.getPackages(exclude = listOf(context.packageName))
                        }.getOrDefault(emptyList())
                        pkgs.count { pi ->
                            val uid = pi.applicationInfo?.uid ?: return@count false
                            runCatching { AuthorizationManager.granted(pi.packageName, uid) }.getOrDefault(false)
                        }
                    }
                    grantedCount = count
                }
            }
        }
        ShizukuStateMachine.addListener(refreshGrantedBadge)
        onDispose { ShizukuStateMachine.removeListener(refreshGrantedBadge) }
    }

    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPadding = GLASS_DOCK_CLEARANCE_DP + navigationBottom
    val dockLabels = tabLabels.map { stringResource(it) }
    val isDark = LocalIsDarkTheme.current
    val isAmoled = LocalAmoledTheme.current
    val effectiveDark = isDark || isAmoled
    val primaryColor = MaterialTheme.colorScheme.primary

    BackdropProvider(
        modifier = Modifier.fillMaxSize(),
        contentKey = pagerState.settledPage,
        overlay = {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomCenter
            ) {
                GlassDockNav(
                    tabs = dockLabels,
                    selectedIndex = pagerState.currentPage,
                    bottomInsetDp = navigationBottom,
                    isDark = isDark,
                    isBlackNightTheme = isAmoled,
                    grantedCount = grantedCount,
                    onTabClick = { index ->
                        if (index != pagerState.currentPage) {
                            scope.launch { pagerState.scrollToPage(index) }
                        }
                    }
                )
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassAura(
            isDark = effectiveDark,
            isBlackNightTheme = isAmoled,
            primaryColor = primaryColor,
            modifier = Modifier.fillMaxSize()
        )
        CenteredContent {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 0
            ) { page ->
                when (page) {
                    0 -> HomeScreen(bottomPadding = bottomPadding)
                    1 -> AppsScreen(
                        bottomPadding = bottomPadding,
                        onGrantedCount = { grantedCount = it }
                    )
                    2 -> PerformanceHardwareScreen(bottomPadding = bottomPadding)
                    3 -> AppRulesScreen(bottomPadding = bottomPadding)
                    4 -> SettingsScreen(bottomPadding = bottomPadding)
                }
            }
        }
        }
    }

    AppUpdateDialog(
        releaseInfo = pendingRelease,
        isDark = effectiveDark,
        primaryColor = primaryColor,
        onDismiss = { pendingRelease = null }
    )
}
