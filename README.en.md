# Shizuku Sam (MaxHz Edition)

<p align="center">
  <b>Samsung One UI Performance Scheduler, Refresh Rate Controller & Battery Health Manager built on Shizuku</b><br>
  <sub>Miuix UI Components · Liquid Glass Floating Dock · Non-Root (ADB) & Root Dual-Mode Engine</sub>
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | <a href="./README.en.md">English</a>
</p>

---

## 📌 Overview

**Shizuku Sam** integrates the **Shizuku privileged service** with a purpose-built **Samsung Galaxy (One UI) system scheduler & hardware enhancer, background & deep sleep controller, and per-app refresh rate rule manager** in a single cohesive application.

The entire app (Level 1, Level 2, Level 3 screens, and all dialogs) is unified under the **Miuix (`top.yukonga.miuix.kmp`) UI system**, a **3-tab Liquid Glass floating dock (`Shizuku` · `Hardware` · `App Rules`)**, **One UI 9 Unified Modal Architecture (100% modal sheet representation for secondary and tertiary menus + in-modal smooth slide navigation, persistent home dashboard and floating dock without flicker)**, and **on-demand subtitle toggles (clean single-line titles by default + long-press any row/card to toggle its explanation in place + a `显示说明 / 隐藏说明` pill button on every section/page header)**. Every section, card title, switch, and secondary screen listed below corresponds 1:1 with the actual `v13.8.54` app UI, with deep adaptation for **Samsung One UI 9 / Android 17**.

---

## 🚀 What's New in `v13.8.54`

1. **Fixed Post-Reboot Wireless ADB Cold-Start Auto-Connect (Online & Offline Boot -> Wi-Fi) (`v13.8.54`)**:
   - **Fixed State Persistence Corruption & Start-on-Boot Default**: Aligned `ShizukuSettings.isKeepStartOnBoot()` default from `false` to `true` (matching `BootCompleteReceiver` manifest default); stopped `ShizukuSettings.setLastSettledState("STOPPED")` from overwriting `LAST_SETTLED_STATE_RUNNING` to `false` (so a transient early-boot failure no longer mimics a manual user stop); cleared `StartupCoordinator` stop-retry flags automatically whenever Shizuku reaches `RUNNING`;
   - **Added Dynamic Direct Boot Unlock Listeners & Fixed `ReconnectTrigger` Pre-Unlock Drop**: Dynamically registered `ACTION_USER_UNLOCKED` and `ACTION_USER_PRESENT` in `ShizukuApplication` (since Android 8.0+ blocks manifest delivery of `ACTION_USER_PRESENT`), deferred `ReconnectTrigger` while `isUserUnlocked == false` without consuming debounce, and added `ReconnectTrigger.onUserUnlocked()` to fire immediately upon unlock;
   - **Fixed Samsung 3000ms Boot Delay on Android 17 & Synchronous Non-Interrupting `AdbStartWorker.enqueue()`**: Checked `adb_wifi_enabled == 0` instead of `isAdbEnabled()` (which is always `true` on Android 17) for the initial 3000ms Samsung stabilization delay, made `AdbStartWorker.enqueue()` synchronous before `BootCompleteReceiver` finishes, and preserved any already-`RUNNING` worker with `ExistingWorkPolicy.KEEP`;
   - **Hardened Cold-Boot Backstops & Diagnostics**: Upgraded `WatchdogWorker` to `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` with foreground promotion and auto-start fallback, added `ADB`-mode fallback in `HomeActivity.checkServerStatus()`, and logged `BOOT_RECEIVER`, `UNLOCK_WAKE`, `RECONNECT_DEFER`, `WORKER_ENQUEUE`, and `WORKER_START` events in `StartupCoordinator`.
2. **Restored Upstream Wireless ADB Boot Auto-Start & Wi-Fi Auto-Reconnect Loop (`v13.8.53`)**:
   - **Restored Upstream `AdbStartWorker` Closed Loop & Network Constraints**: Removed the `allowEnableWifi = false` deadlock and `StartupCoordinator` 3-retry hard cap; restored Samsung One UI boot stabilization delay (`3000ms`), `maxSamsungResets = 4`, `15s` mDNS discovery timeout with loopback fallback, `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, reliable `ContentObserver` cleanup in `finally`, and `Result.retry()` backoff; updated `EnvironmentUtils.isWifiRequired()` to verify live `127.0.0.1` port availability so WorkManager applies `NetworkType.CONNECTED` whenever no local TCP port is open;
   - **Ported Upstream `ReconnectTrigger` (`ConnectivityManager.NetworkCallback`)**: Registered in `ShizukuApplication.onCreate()` to automatically start Shizuku when Wi-Fi reconnects (or joins after an offline boot) and restore `adb_wifi_enabled = 1` if Android cleared it on Wi-Fi drop;
   - **Aligned `WatchdogService`, `BootCompleteReceiver`, `AndroidManifest.xml`, and Settings**: Added `cooldownRetryJob` and `60s` stability reset to `WatchdogService`, declared `USER_PRESENT`, `MY_PACKAGE_REPLACED`, `QUICKBOOT_POWERON`, `ACCESS_WIFI_STATE`, and WorkManager `SystemForegroundService` (`shortService|specialUse`) in `AndroidManifest.xml` while preserving Root's 8-attempt `su` boot retry; fixed the Start-on-Boot toggle so it preserves `ADB` launch mode (never overwriting it to `ROOT`) and never disables `BootCompleteReceiver`; eliminated all remaining `ADB_ENABLED` writes so the USB debugging switch is never modified.
3. **Aligned Offline / No-Wi-Fi Wireless ADB Startup with Upstream `ShizukuPlus` (`13.7.0.r3460`) (`v13.8.52`)**:
   - **Restored Pre-Launch `tcpip:5555` Transition with Wireless TLS Fallback**: Before launching `shizuku_server` in `AdbStarter.startAdb()` (preventing `adbd` restarts from killing a running `uid 2000` server), prepares `adb_allowed_connection_time=0` via the authenticated `uid 2000` shell and switches `adbd` onto persistent `127.0.0.1:5555` so non-Root wireless ADB launches work seamlessly without Wi-Fi; if `5555` does not bind, safely falls back to Root TCP activation (when available) or rediscovers the active wireless TLS port via `AdbMdns` to avoid `ECONNREFUSED`;
   - **Synced Upstream `getLiveAdbTcpPort()` (`3ba8a3f`) to Eliminate Post-Reboot False Positives**: Added `EnvironmentUtils.getLiveAdbTcpPort()` reading only live `service.adb.tcp.port` and adopted it in `HomeActivity`, `AdbStartWorker`, `StartWirelessAdbViewHolder`, and `EnvironmentUtils.isWifiRequired()` so stale `persist.adb.tcp.port` values after a reboot no longer trigger `Connection refused` against a closed `5555` port;
   - **Synced Boot & Idle TCP `5555` Re-Activation (`d997818`) and Android 17 / Device Owner `Settings.Global` Fallback (`81acaaf`)**: Re-enables `127.0.0.1:5555` asynchronously on `BOOT_COMPLETED` and in `HomeActivity.checkServerStatus()` whenever no `uid 2000` server is running, guards `Settings.Global` writes with Device Owner fallback, and adds multi-attempt loopback probing in `AdbStartWorker`; the home status pill badge automatically reflects the active app version.
4. **Dynamic App Version in Home Running Status Pill Badge (`v13.8.51`)**:
   - Bound the home status card's running pill badge (`• ADB · v<version>` / `• Root · v<version>`) in `HomeGlassScreen.kt` dynamically to `BuildConfig.VERSION_NAME` so every future release automatically displays its current app version, while keeping the Service Version tile (`v13.7`) showing the underlying Shizuku protocol version (`SERVER_VERSION`) for full client compatibility.
5. **Fixed Direct Boot `WorkManager` Crash & `MaxHzService` 6-Hour `dataSync` Timeout Crash Captured on SM-S928B (`v13.8.50`)**:
   - **Fixed `WorkManager is not initialized properly` Crash on Unlock**: Implemented on-demand `Configuration.Provider` initialization in `ShizukuApplication`, removed the conflicting default `androidx.work.WorkManagerInitializer` in `AndroidManifest.xml`, and guarded `ShizukuReceiverStarter.cancelAdbStart()` against pre-unlock calls so `WatchdogService` and `HomeActivity` never crash after Direct Boot unlock;
   - **Fixed 6-Hour `ForegroundServiceDidNotStopInTimeException` on `MaxHzService`**: Migrated persistent `MaxHzService` from `dataSync` (which Android 15–17 terminates and crashes after 6 hours) to `specialUse` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` and updated `startForeground()` accordingly.
6. **Fixed Root Launch Failing to Open `127.0.0.1:5555` for Offline Wireless Start (`v13.8.49`)**:
   - **Fixed `libsu` `Shell.cmd(*cmd)` Split-Line Bug in `AdbStarter.enableAdbTcp()`**: Replaced array-spread arguments (which `libsu` interpreted as separate broken shell lines instead of a single command) with complete shell lines (`setprop service.adb.tcp.port`, `persist.adb.tcp.port`, `adb.network.port`) so Root launches genuinely configure ADB TCP port `5555`;
   - **Added `adbd` Restart Polling & Process-Scoped Execution**: Polls `127.0.0.1:5555` after `setprop ctl.restart adbd`, falls back to `stop adbd` / `sleep 0.2` / `start adbd` if still closed, and invokes `AdbStarter.enableAdbTcpAsync()` from `StarterActivity` so the 350ms auto-dismiss no longer cancels TCP configuration;
   - **Added `TCP_ENABLE` Event Telemetry**: Records port open state, property status, and `adbd` service state directly into `StartupCoordinator` diagnostic logs.
7. **Fixed 18s Binder Timeout After Wireless ADB Launch on Android 17 (`v13.8.48`)**:
   - **Prevented Post-Launch `adbd` Restarts from Killing `shizuku_server`**: Removed SELinux-denied `shell:setprop ... 5555`, `adbClient.command("tcpip:$tcpPort")`, and the delayed background `enableAdbTcp(5555)` call from `AdbStarter.startAdb()` so restarting `adbd` no longer sends `SIGKILL` to the newly forked `uid 2000` `shizuku_server` inside `adbd`'s cgroup;
   - **Restricted `enableAdbTcp(5555)` to Root-Only with `uid 2000` Guard**: Changed `AdbStarter.enableAdbTcp()` to execute exclusively via `su` and skip whenever an ADB-mode (`uid == 2000`) server is running; updated `HomeActivity.checkServerStatus()` to apply TCP `5555` persistence only when Root service (`uid == 0`) is active;
   - **Upstream Android 17 Starter & Server Compatibility**: Aligned `starter.cpp` child signal isolation (`SIGHUP`/`SIGPIPE`/`SIGTERM`/`SIGQUIT`/`SIGTSTP`) and `switch_cgroup()` across all UIDs, prepended `LD_LIBRARY_PATH=$nativeLibDir` in `Starter.internalCommand`, and switched `ShizukuService.attachApplication()` to `Android17Compat.grantRuntimePermission()` catching `Throwable`.
8. **Fixed Wireless ADB `tcpip:5555` `ECONNREFUSED` Failure & Clipped Starter Dialog Buttons (`v13.8.47`)**:
   - **Launch Server Before Switching TCP Port**: Updated `AdbStarter.startAdb()` to execute `Starter.internalCommand` immediately on the active authenticated TLS port (e.g. `40935`/`46651`) before setting `service.adb.tcp.port` / `persist.adb.tcp.port` / `adb.network.port` and sending `tcpip:5555`, eliminating `ECONNREFUSED` failures when `adbd` restarts on Samsung One UI 9 / Android 17;
   - **Synced Upstream `ShizukuPlus` (`a6e5b3d3`) `enableAdbTcp(5555)` Self-Healing**: Automatically configures `adbd` TCP `5555` (including Samsung `adb.network.port` and `ctl.restart`/`adbd` restart fallback) across ADB start, Root start, `HomeActivity.checkServerStatus()`, and `RootBootScriptHelper`;
   - **Fixed Starter Dialog Bottom Action Button Clipping**: Increased modal max height to `78%` portrait (`86%` landscape), compacted terminal height on errors, and restored outer vertical scrolling so `重试 5555`, `开发者选项`, `重试`, and `复制日志` remain fully visible and unclipped.
9. **100% Upstream Alignment with `ShizukuPlus` Wireless ADB Start Flow & Idle UI (`v13.8.46`)**:
   - **Aligned Home mDNS Discovery & Wireless Start Sequence**: Added background `TLS_CONNECT` discovery in `HomeActivity`, writes `adb_allowed_connection_time = 0L` without prematurely toggling `adb_wifi_enabled = 1` before probing loopback, and follows upstream port precedence (loopback / home-discovered port -> `getAdbTcpPort()` -> `stopTcp()` when non-TCP mode -> `AdbDialogFragment`);
   - **Non-Blocking `LocalNetworkGate` & Upstream `RootBootScriptHelper`**: Aligned `LocalNetworkGate` with upstream's non-blocking `LocalNetworkPermission` and restored `RootBootScriptHelper` to remove non-upstream `adb.tcp.port` `setprop` injection;
   - **Clean Idle Hero Card State**: Stopping the service cancels scheduled workers and returns the home status badge cleanly to Pending (`待激活`).
10. **Fixed Offline (No Wi-Fi) Wireless ADB Startup & Root Manual Stop Auto-Restart (`v13.8.45`)**:
   - **Restored `v13.8.41` offline `127.0.0.1:5555` fast-path**: Fixed `AdbPortProber` probing cellular WAN IPs when Wi-Fi is disabled, restored `5555`-first port priority, and removed stale negative caching so offline `5555` startup works immediately without Wi-Fi or permission prompts;
   - **Restored `127.0.0.1` loopback connection reliability**: Kept `TLS_CONNECT`, `tcpip:5555` transitions, `StarterActivity`, and `AdbStartWorker` fast-paths strictly on `"127.0.0.1"` before background gates (plus `setprop persist.adb.tcp.port 5555` in `RootBootScriptHelper`);
   - **Fixed Root auto-restart loop after clicking "Stop Service"**: Added `performManualStopService()` in `HomeActivity` to set `STOPPING`, persist stopped state, cancel auto-retry, and stop `checkServerStatus()` from resetting `rootAutoStartAttempted` or restarting Root when settled state is stopped.
11. **Aligned Wireless ADB Pairing & mDNS Discovery with Upstream `ShizukuPlus` & `Shizuku-Next` (`v13.8.44`)**:
    - Fixed infinite "Searching for wireless debugging service" caused by `NetworkOnMainThreadException`, added serial `resolveQueue` + 3-tier `isDeviceAddress()`, prioritized `"127.0.0.1"` in `pairWithFallback()`, and hardened split-screen / pop-up pairing lifecycle.
12. **Startup & Compatibility Hardening (`v13.8.42` ~ `v13.8.43`)**:
    - Removed overly strict foreground hard blocks in `LocalNetworkGate`, redesigned the `StarterActivity` modal with adaptive height and 18s timeout failure actions, aligned `targetSdk` to `36` (with `compileSdk 37`), added `StartupCoordinator` diagnostics, and enabled offline Game List editing.
13. **Core Stability & System Safeguards (`v13.8.24` ~ `v13.8.41`)**:
    - **Root Boot Auto-Start & Watchdog Self-Healing (`v13.8.41`)**: Early-boot `su` readiness retries (up to 8 attempts), `BootCompleteReceiver` `goAsync()` protection, and automatic Watchdog recovery;
    - **System Guards & Instant UX (`v13.8.27` ~ `v13.8.40`)**: Titanium Liquid Glass architecture with 0ms reactive theme switching, 0ms authorized apps dialog, persistent Accessibility self-healing, and safeguards preventing unintended DPI/resolution changes or USB debugging auto-reopen.

---

## ✨ Complete UI & Secondary Screen Reference

### 1. Tab 1: `Shizuku` (Wireless Pairing & Privileged Service Channel)

1. **Hero Status Card (`Shizuku Sam`)**
   - **When Stopped (`Pending`)**: Shows wireless debugging environment or local loopback port detection status, with a primary **`Start via Wireless Debugging`** button.
   - **When Running (`Root / ADB · v13.x`)**: Displays three status tiles (**`Service Version`**, **`Execution Mode` (`ROOT Mode` / `ADB Mode`)**, and **`Authorized Apps`**) and three action buttons:
     - **`Manage Authorized Apps`**: Manage third-party apps granted Shizuku permission.
     - **`Terminal (rish)`**: Export `rish` scripts to run privileged shell commands in terminal apps.
     - **`Stop Service`**: Opens a top-level Miuix `WindowDialog` confirmation prompt to stop the Shizuku service.
2. **`Wireless Debugging Pairing` (Shown when stopped)**
   - **`Hands-Free Auto Pairing`**: Enable the Accessibility Service to automatically detect the wireless debugging pairing dialog and enter the 6-digit pairing code.
   - **`Wireless Pairing Wizard`**: View step-by-step pairing instructions or manually enter the 6-digit code.
   - **`Developer Options`**: Jump directly to System Settings -> Developer Options -> Wireless Debugging.
3. **`More Launch Methods` (Shown when stopped)**
   - **`Start via Root`**: One-tap direct startup for rooted devices without PC or Wi-Fi.
   - **`Start via PC`**: Connect your phone to a PC via USB and run the starter script in terminal.
4. **`Management & Backup Channels` (Shown when running)**
   - **`Reconnect Debugging`** (ADB mode only): Rescan local loopback wireless debugging ports and refresh the ADB token connection.
   - **`Restart via Root`**: Switch the running service to Root mode.
   - **`PC ADB Launch Command`**: View and copy the PC `adb` starter command.

---

### 2. Tab 2: `Hardware` (System Scheduling & Hardware Enhancements)

#### 1. `Performance Mode` (3-Mode Segmented Switch)
- **`System Default` (`Balanced`)**: Restores stock Samsung scheduling and adaptive refresh rate, clearing all custom scripts and limits.
- **`Adaptive Saver` (`Battery Priority`)**: Enables light system power saving while unlocking **120Hz adaptive high refresh rate + Quick Doze**.
- **`Game Max` (`Full Performance`)**: Locks CPU/GPU full performance scheduling and fast touch response with unthrottled refresh rate.

#### 2. `Hardware & Experience Enhancements`
- **`Bypass Charging (Pass-Through)`**: Powers the motherboard directly while gaming on a charger, keeping the phone cool and protecting battery lifespan (requires a PPS charger and battery ≥ 20%).
- **`Battery Charging Protection (80% / 75%)`**:
  - Toggle the right-hand switch to start/stop charging protection directly;
  - Tap the row to open the Miuix `WindowDialog` with **`80/75 Daily`**, **`85/80 Balanced`**, and **`90/85 Travel`** presets, custom **Stop Charging (%)** and **Resume Charging (%)** inputs, **`Restore Default`**, and **`Apply & Enable`**.
- **`Game Auto High-Hz Boost`** (Tap to open the **`Game Mode Auto Switch`** secondary screen):
  - **`Game Mode Auto Switch`**: Master switch **`Enable Game Auto Switch`**; detects foreground games to apply target performance and restores your pre-game daily snapshot upon exit.
  - **`Default In-Game Target Mode`**: Choose **`System Default`** / **`Adaptive Saver High-Hz`** / **`Game Performance Mode`** as the global fallback for games without a custom override.
  - **`Background Hold Duration`**: Choose **`30s`** / **`60s (Recommended)`** / **`120s`**.
  - **`Game List` (Offline Editing, Manual Package Addition & Per-Game Profile Override)**:
    - Even when Shizuku / Root is not running, you can open the app picker, search by app label or package name, add packages manually via **Add by Package Name** (`包名添加`), and configure per-game target profiles (applied automatically once privileged service starts);
    - Action buttons: **`+ Add Game`**, **`Add by Package Name`**, **`Add to Quick Settings`** (adds the Game Mode QS Tile), and **`Clear List`**;
    - Each game row includes a dedicated mode pill (**`System Default ▾`** / **`Performance Mode ▾`** / **`Saver High-Hz ▾`**) to assign a per-game target profile:
      1. **`Follow Global Default`**
      2. **`System Default (Lift Saver Throttle · Cool)`** (ideal when daily mode is `Adaptive Saver`—lifts Battery Saver CPU throttling for lightweight games without excess heat)
      3. **`Game Performance Mode (Full Boost)`** (ideal for heavy 3D games)
      4. **`Adaptive Saver High-Hz (Saver + 120Hz)`** (ideal for casual/card games)
- **`Real-Time FPS Overlay`**: Displays zero-latency SurfaceFlinger real-time FPS and power consumption in the top-left corner.
- **`Outdoor High Brightness Mode`**: Temporarily boosts peak physical brightness under direct sunlight.
- **`Battery Info & Health`**: Opens a scrollable Miuix `WindowDialog` reading real-time battery level, temperature, charging status, current, voltage, cycle count, and Samsung factory health, with a **`Refresh Data`** button.
- **`App Cold Launch Boost & Cleanup`** (Tap to open the **`App Launch Boost`** secondary screen):
  - Card 1 **`ART Machine Code Precompilation`** (`v13.8.7` Plan A UI overhaul with Foreground Service + real-time notification/status-bar progress & CPU WakeLock keepalive): Four action buttons:
    - **`Selected Apps Precompile`** (`自选应用编译`) (`v13.8.10` Plan A Segmented Tabs upgrade): Multi-select app picker featuring One UI 9 styled Segmented Tabs for **`⚡ Not Compiled (N)`** and **`✅ Compiled (M)`**, isolated selection safety, **`Profile-Guided (Recommended)` (`speed-profile`)**, **`Full Speed` (`speed`)**, and **`Reset Cache` (`--reset`)**, real-time compilation progress with one-click **`Send to Background`** (`转到后台`);
    - **`Optimize System & Launcher`** (`优化系统与桌面`): Runs profile-guided speed optimization on Launcher, SystemUI, and system core components for instant butter-smooth navigation;
    - **`Optimize All Apps`** (`全部应用极速优化`): Batch optimizes all installed apps using `speed-profile` to eliminate cold launch lag across the system;
    - **`Clear Compiled Cache`** (`清除编译缓存`): Clears compiled native machine code caches and restores stock defaults.
  - Card 2 **`App Cache & Cached Process Cleanup`**: Tap **`Clean & Release Now`** to run `pm trim-caches` and `am kill-all`.

#### 3. `Background & Deep Sleep`
- **`Background Process Freezer (Tombstone)`**: Enables Android's native Freezer to freeze cached background processes.
- **`Screen-Off Deep Sleep Parameters`** (Tap to open the **`Screen-Off Deep Sleep`** secondary screen):
  - Master **`On / Off`** switch;
  - Maintenance settings: **`No Maintenance`** switch + **`Initial Maintenance Window Interval`** slider (`10 min ~ 120 min`);
  - **`Manage Battery Usage`** card: **`Check Current Standby State`**, **`Standby Wakeup Guard`**, **`Background Protection List`**, **`Recent Doze History`**, and **`Manage Battery Usage`**.
- **`Limit Background Autostart`**: Blocks background broadcast autostart and chain wakeups.
- **`Limit Background Location`**: Limits background location request intervals to 30 minutes.
- **`Limit Scanning & Sync`**: Disables background implicit Wi-Fi / Bluetooth / nearby scanning and redundant auto-sync.

#### 4. `System Maintenance & Extensions`
- **`Force All Apps Resizable / Multi-Window`**: Unlocks window restrictions so all apps support split-screen and pop-up view.
- **`Standby Wakeup Guard`** (Tap to open secondary screen):
  - Includes **`Enable Standby Wakeup Guard`**, **`Start Scan`** (analyzes battery/alarm/standby bucket stats to recommend abnormal apps with **`One-Tap Add Suggested`**), and **`Guard List`** management.
- **`Geek Lab`** (Opens 3-item dialog):
  - **`Unlock Restricted Settings`**: Grants `ACCESS_RESTRICTED_SETTINGS` via privileged command to bypass Android 13+ Accessibility restricted settings blocks;
  - **`Background Protection Whitelist`** (Opens **`Background Protection List`**): Filter by **`All` / `User Apps` / `System Apps`**, search, and toggle Doze whitelist protection or AppOps background restriction per app;
  - **`Quick System Diagnostics`**: Inspects active privileged channel, Accessibility service, and bypass charging node support.
- **`Restore System Defaults`**: Clears all custom scheduling, power saving, refresh rate, and system tweaks back to stock defaults.
- **`User Manual & Help`**: Opens documentation and troubleshooting guides.

---

### 3. Tab 3: `App Rules` (Per-App Refresh Rate Rules)

1. **`Foreground App Detection`**: Monitors active foreground apps via the Accessibility Service and switches refresh rates seamlessly.
2. **`Scenario Presets` (2×2 Quick Pills)**
   - **`Daily Adaptive` (`10~120Hz`)**
   - **`Video Saver` (`60Hz`)**
   - **`Reading` (`10~60Hz`)**
   - **`Gaming Max` (`120Hz`)**
3. **`App Rule Configuration`**
   - Select any installed app, toggle **`Adaptive Refresh Rate`**, choose **`Max Refresh Rate`** (`120Hz` / `90Hz` / `60Hz` / `48Hz`) and **`Min Refresh Rate`** (`60Hz` / `48Hz` / `30Hz` / `24Hz` / `10Hz`) via top-level Miuix `WindowDropdownPreference` menus, and **`Save Rule`** or **`Delete Rule`**.
4. **`Configured Rules (N)`**: Displays all configured per-app rules with one-tap editing, individual `✕` removal, or **`Clear All Rules`**.
5. **`Advanced High-Hz & Power Calibration`**
   - **`Why Some Apps (e.g. TikTok) Lock at 60Hz?`**: Tap **`Open Developer Options`** to jump to Developer Options and automatically scroll to Samsung's **"More settings" -> "Disable app compatibility policies"** to unlock 120Hz in video/streaming apps.
   - **`LTPO Adaptive Calibration`**: Tap **`Activate Adaptive Refresh`** to activate 1Hz~120Hz hardware adaptive refresh and clear residual locks.

---

### 4. Quick Settings Tiles & Top-Right `Settings`

- **Quick Settings Tiles**:
  - **`Game Mode` Tile**: Cycle through `System Default` / `Adaptive Saver` / `Game Max` from the notification shade.
  - **`Outdoor Mode` Tile**: Toggle peak outdoor brightness (HBM) from the notification shade.
- **Top-Right `Settings` Screen (`SettingsGlassScreen`)**:
  - **`Startup & Persistence`**: `Start on boot (root)`, `Watchdog service`, `Keep ADB TCP mode after wireless start`, `ADB TCP port`.
  - **`Appearance & Theme`**: `Dark theme` (Follow system / Always on / Always off), `Black night theme` (Pure black OLED), `Use system theme color` (Android 12+).
  - **`Language & Internationalization`**: Switch app display language.
  - **`Updates & System Diagnostics`**: Includes `Check for Updates`, `Auto-Check for Updates on Launch`, and `System Environment & Connection Diagnostics` (inspects local network permission status, actual `host:port` endpoint, port probing, state machine & retry counters, with one-tap diagnostic log copy).

---

## 📦 Build from Source

- **JDK**: Java 21
- **Android SDK**: `compileSdk 37` / `targetSdk 36` / `minSdk 26`

```bash
git clone https://github.com/WEIHEWU/shizuku-sam.git
cd shizuku-sam
./gradlew :manager:assembleRelease
```

---

## 📄 License & Credits

- Built upon [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku) under the [Apache License 2.0](./LICENSE).
- UI powered by [miuix-kotlin-multiplatform](https://github.com/miuix-kotlin-multiplatform/miuix) and [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass).
