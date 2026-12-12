package moe.shizuku.manager.service

import android.content.Intent
import moe.shizuku.manager.ShizukuSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure decision tests for Watchdog's direct `127.0.0.1:5555` loopback fast-revival, screen-off
 * deferral (preventing circuit-breaker burnout while locked), unlock action filtering, and
 * unlock signal debouncing.
 */
class WatchdogRecoveryDecisionTest {

    @Test
    fun `direct tcp fast revival is allowed for usb and wireless with tcp mode`() {
        assertTrue(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.USB, tcpMode = false, tcpPort = 5555))
        assertTrue(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.USB, tcpMode = true, tcpPort = 5555))
        assertTrue(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.WIRELESS, tcpMode = true, tcpPort = 5555))
        assertTrue(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.WIRELESS_NO_NETWORK, tcpMode = true, tcpPort = 5555))
    }

    @Test
    fun `direct tcp fast revival is skipped without tcp mode, valid port, or for root and system`() {
        assertFalse(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.WIRELESS, tcpMode = false, tcpPort = 5555))
        assertFalse(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.WIRELESS, tcpMode = true, tcpPort = -1))
        assertFalse(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.USB, tcpMode = true, tcpPort = 0))
        assertFalse(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.ROOT, tcpMode = true, tcpPort = 5555))
        assertFalse(shouldAttemptDirectTcp(ShizukuSettings.StartMethod.SYSTEM, tcpMode = true, tcpPort = 5555))
    }

    @Test
    fun `screen off defers wireless restarts when no local tcp port is listening`() {
        assertTrue(
            shouldDeferRestartWhileScreenLockedOrOff(
                screenLockedOrOff = true,
                startMethod = ShizukuSettings.StartMethod.WIRELESS,
                directTcpListening = false
            )
        )
        assertTrue(
            shouldDeferRestartWhileScreenLockedOrOff(
                screenLockedOrOff = true,
                startMethod = ShizukuSettings.StartMethod.WIRELESS_NO_NETWORK,
                directTcpListening = false
            )
        )
        assertTrue(
            shouldDeferRestartWhileScreenLockedOrOff(
                screenLockedOrOff = true,
                startMethod = ShizukuSettings.StartMethod.USB,
                directTcpListening = false
            )
        )
    }

    @Test
    fun `screen off still allows silent direct tcp revival and root restarts`() {
        assertFalse(
            shouldDeferRestartWhileScreenLockedOrOff(
                screenLockedOrOff = true,
                startMethod = ShizukuSettings.StartMethod.WIRELESS,
                directTcpListening = true
            )
        )
        assertFalse(
            shouldDeferRestartWhileScreenLockedOrOff(
                screenLockedOrOff = true,
                startMethod = ShizukuSettings.StartMethod.ROOT,
                directTcpListening = false
            )
        )
        assertFalse(
            shouldDeferRestartWhileScreenLockedOrOff(
                screenLockedOrOff = false,
                startMethod = ShizukuSettings.StartMethod.WIRELESS,
                directTcpListening = false
            )
        )
    }

    @Test
    fun `unlock action accepts user present and unlocked screen on only`() {
        assertTrue(shouldHandleUnlockAction(Intent.ACTION_USER_PRESENT, keyguardLocked = true))
        assertTrue(shouldHandleUnlockAction(Intent.ACTION_USER_PRESENT, keyguardLocked = false))
        assertTrue(shouldHandleUnlockAction(Intent.ACTION_SCREEN_ON, keyguardLocked = false))
        assertFalse(shouldHandleUnlockAction(Intent.ACTION_SCREEN_ON, keyguardLocked = true))
        assertFalse(shouldHandleUnlockAction(Intent.ACTION_SCREEN_OFF, keyguardLocked = false))
        assertFalse(shouldHandleUnlockAction(null, keyguardLocked = false))
    }

    @Test
    fun `unlock debounce suppresses duplicate broadcasts inside the window`() {
        assertFalse(isWithinDebounceWindow(nowMs = 1_000L, lastEventMs = 0L, debounceMs = 450L))
        assertTrue(isWithinDebounceWindow(nowMs = 1_000L, lastEventMs = 1_000L, debounceMs = 450L))
        assertTrue(isWithinDebounceWindow(nowMs = 1_449L, lastEventMs = 1_000L, debounceMs = 450L))
        assertFalse(isWithinDebounceWindow(nowMs = 1_450L, lastEventMs = 1_000L, debounceMs = 450L))
        assertFalse(isWithinDebounceWindow(nowMs = 2_000L, lastEventMs = 1_000L, debounceMs = 450L))
    }

    @Test
    fun `user present is never swallowed by a preceding screen on signal`() {
        assertFalse(
            shouldDebounceUnlockSignal(
                kind = UnlockSignalKind.USER_PRESENT,
                nowMs = 1_120L,
                lastScreenOnMs = 1_000L,
                lastUserPresentMs = 0L,
                lastForegroundMs = 0L,
                debounceMs = 450L
            )
        )
        assertTrue(
            shouldDebounceUnlockSignal(
                kind = UnlockSignalKind.USER_PRESENT,
                nowMs = 1_150L,
                lastScreenOnMs = 1_000L,
                lastUserPresentMs = 1_120L,
                lastForegroundMs = 0L,
                debounceMs = 450L
            )
        )
        assertTrue(
            shouldDebounceUnlockSignal(
                kind = UnlockSignalKind.SCREEN_ON,
                nowMs = 1_200L,
                lastScreenOnMs = 0L,
                lastUserPresentMs = 1_120L,
                lastForegroundMs = 0L,
                debounceMs = 450L
            )
        )
        assertFalse(
            shouldDebounceUnlockSignal(
                kind = UnlockSignalKind.FOREGROUND,
                nowMs = 1_250L,
                lastScreenOnMs = 1_000L,
                lastUserPresentMs = 1_120L,
                lastForegroundMs = 0L,
                debounceMs = 450L
            )
        )
    }

    @Test
    fun `unlock signal kind inference maps external trigger reasons accurately`() {
        assertTrue(inferUnlockSignalKind("accessibility-user-present") == UnlockSignalKind.USER_PRESENT)
        assertTrue(inferUnlockSignalKind("user-present") == UnlockSignalKind.USER_PRESENT)
        assertTrue(inferUnlockSignalKind("screen-on-unlocked") == UnlockSignalKind.SCREEN_ON)
        assertTrue(inferUnlockSignalKind("main-activity-on-start") == UnlockSignalKind.FOREGROUND)
    }

    @Test
    fun `authoritative unlock treats screen as unlocked even if keyguard lags`() {
        assertFalse(
            shouldDeferRestartWhileScreenLockedOrOff(
                screenLockedOrOff = false,
                startMethod = ShizukuSettings.StartMethod.WIRELESS,
                directTcpListening = false
            )
        )
    }
}
