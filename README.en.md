# Shizuku Sam (MaxHz Edition)

<p align="center">
  <b>Samsung One UI Performance Scheduler, Refresh Rate Controller &amp; Battery Health Manager built on a clean Shizuku-Next base</b><br>
  <sub>Stock Shizuku-Next Startup &amp; Watchdog Core · Miuix + Liquid Glass 5-Tab UI · Full EN / 简中 / 繁中 Localization · Lightweight In-App Updater · Non-Root (ADB) &amp; Root</sub>
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | <a href="./README.en.md">English</a>
</p>

---

## 📌 Positioning

**Shizuku Sam (`v14.0.46-next`)** is rebuilt cleanly from upstream **[Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next)**:

- **Untouched Upstream Startup & Keep-Alive Core**: Preserves upstream wireless debugging discovery (`AdbMdns` / `AdbStarter` / `AdbStartWorker`), boot & direct-boot auto-start (`BootCompleteReceiver` / `LockedBootStartService`), Watchdog recovery (`WatchdogService`), and Wi-Fi reconnection logic with zero modifications to core startup directories.
- **Physically Debloated (~3.6 MB Release APK)**: Completely removes unused upstream `Modules`, `Labs`, Stealth Mode, auto-disable USB debugging, duplicate pairing accessibility service, TV/Watch remnants, and unneeded permissions/resources, shipping only `arm64-v8a` / `armeabi-v7a`.
- **Miuix + Liquid Glass Anti-Bleed Tuning**: Unified across all 5 tabs and modal dialogs using Miuix (`top.yukonga.miuix.kmp`) and high-opacity frosted glass (`0.92` light / `0.90` dark dialog surfaces, `28dp` blur radius, `0.45` modal scrim; `0.85` / `0.82` floating dock) to eliminate background text bleed-through while keeping a crisp glass aesthetic.
- **Full Trilingual Localization (English / Simplified Chinese / Traditional Chinese)**: Every screen, dialog, notification, Quick Settings tile, and toast is backed by aligned trilingual string resources with zero hardcoded mixed-language text and instant in-app language switching.
- **Decoupled Samsung One UI Enhancements**: All Samsung scheduling, adaptive high-Hz, battery protection, and per-app refresh rate features live in an isolated `moe.shizuku.manager.maxhz` package—never touching system DPI/resolution or the USB debugging switch.
- **Coolapk-Style Liquid Glass Dock**: Press/drag pops out a 1.24x live magnifying refractive lens (SDF edge refraction, RGB dispersion, Fresnel rim, rubber-band clamping, underdamped snap); Home/Apps/Rules hero cards upgraded to real edge-refractive glass; synced upstream Shizuku-Next Android 17 core fixes.

---

## ✨ Key Features

### 1. `Shizuku` · Wireless Debugging & Service Hub
- **Liquid Glass Hero Status Card**: Live service status, execution mode (Root / ADB), transport channel, UID, and reliable Start / Restart / Stop controls (Restart gracefully exits the running server via Binder, waits for disconnect, and pre-warms the Root shell to prevent UID/state-machine races).
- **Always-Visible "Start via Root" Entry**: Permanently available in the Home launch hub (compatible with **Magisk / KernelSU / APatch** even before pre-granting root; shows a clear Toast when root is denied without silently falling back).
- **Wireless Pairing & Multi-Channel Launch**: Direct wireless debugging launch, pairing wizard/dialog, Developer Options shortcut, USB ADB launch, and PC ADB command copy.

### 2. `Apps` · Streamlined App Authorization
- **3-Tab Filter**: Clean `All` / `Granted` / `Ungranted` segmented filter with search and a `Show System Apps` toggle.
- **Instant Toggle**: Grant or revoke Shizuku permission per app with optional biometric/device credential confirmation.

### 3. `Hardware` · Samsung One UI Scheduling & Battery Health
- **3-Tier Performance Scheduler (with LTPO High-Hz)**:
  - **`System Default`**: Restores stock Samsung scheduling and adaptive refresh rate.
  - **`Adaptive Saver`**: Enables light power saving while unlocking **120Hz adaptive refresh rate + Quick Doze** (zero DPI/resolution changes).
  - **`Game Max`**: Unlocks full CPU/GPU scheduling and fast touch response.
- **Battery & Hardware Controls**:
  - **Bypass Charging (Pass-Through)**: Powers the motherboard directly while plugged in during gaming (PPS charger + ≥ 20% battery).
  - **Charging Limit Protection**: `80/75`, `85/80`, `90/85` presets and custom stop/resume thresholds.
  - **Battery Health & Telemetry**: Live level, temperature, current, voltage, cycle count, and Samsung factory health.
  - **Game Auto-Boost, Real-Time FPS Overlay & Outdoor HBM**: Automatic per-game profiles, SurfaceFlinger FPS overlay, and Quick Settings tiles.
- **ART Precompilation & Deep Sleep**:
  - **ART (`dex2oat`) Precompilation**: System/launcher boost, selective (`speed-profile` / `speed`) or full user app background compilation, and cache cleanup.
  - **Background & Deep Sleep**: Native Android Freezer, Quick Doze maintenance window tuning, standby abnormal wakeup scanner & guard, background autostart/location/scan limits, and Doze whitelist manager.

### 4. `App Rules` · Per-App Refresh Rate Rules
- **Single Clear Accessibility Entry**: Only one entry appears in Android Accessibility Settings (**`Shizuku · Refresh Guard`** / **`Shizuku · 刷新率感知`**) for foreground app refresh-rate switching.
- **Presets & Custom Rules**: Quick presets (`10~120Hz`, `60Hz`, `10~60Hz`, `120Hz`), per-app min/max Hz configuration, streaming 120Hz developer-options helper, and LTPO calibration.

### 5. `Settings` · Startup, Appearance & Lightweight In-App Updates
- **Streamlined 3-Choice Default Start Method**: Offers only **Wireless Debugging (`WIRELESS`)**, **Root (`ROOT`)**, and **USB (`USB`)** (automatically and silently migrates any legacy `SYSTEM` config), synced in real time with the Home screen. **When enabling Start on Boot, explicitly set Default Start Method to Wireless Debugging or Root.**
- **Native Startup & Lock-Screen Self-Healing Controls**: Start on boot, Watchdog service (with in-process `127.0.0.1:5555` silent fast-revival in TCP mode, separated `SCREEN_ON`/`USER_PRESENT` debounce for instant fingerprint unlock recovery, screen-off circuit-breaker protection, plus **zero-overhead Accessibility keep-alive boost guide** & `MainActivity` fallbacks), **Background processes (`PhantomProcessKiller` child-process restriction toggle)**, Wait for Wi-Fi (compatible with no-internet LAN Wi-Fi and metered phone hotspots), Force Wireless Debugging, TCP mode, and persistent ADB port.
- **Appearance & Trilingual UI**: Light / Dark / System theme, Pure Black AMOLED mode, Material You dynamic color & custom accent palette, plus instant switching across English / Simplified Chinese / Traditional Chinese.
- **Zero-Bloat GitHub Release Updater**: Built strictly on native `HttpURLConnection`, `org.json.JSONObject`, system `DownloadManager`, and `FileProvider`—automatically excludes Watch APKs to prevent cross-package installs, with manual check, 24-hour quiet startup check toggle, changelog preview, and one-tap in-app download & install.

---

## 🌿 Branch Structure

| Branch | Purpose |
| :--- | :--- |
| **`main`** | **Samsung Phone Edition (Primary)** — `v14.0.46-next` built on the clean `Shizuku-Next` base |
| **`watch`** | **Wear OS Watch Edition** — Dedicated branch tailored for Galaxy Watch / Wear OS devices |
| **`legacy-v13`** | **Legacy Archive** — Full archive of the previous `v13.8.x` codebase |

---

## 🔄 Upgrade & Installation

- **Package ID**: `moe.shizuku.privileged.api`
- **Version**: `v14.0.46-next` (`versionCode = 140046`)
- **APK Size**: **~3.6 MB**
- **Signing Certificate SHA-256**: `b286c0089231030f28025e44de1e019f8969dbc9859191949ce331c4902c35c2`
- **In-Place Upgrade**: Shares the exact package name and signing key with legacy `v13.8.x` (`140046` > `130854`), allowing direct overwrite without data loss:
  ```bash
  adb install -r releases/Shizuku-Sam-v14.0.46-next.apk
  ```

---

## 📦 Build from Source

- **JDK**: Java 21
- **Android SDK**: `compileSdk 37` / `minSdk 24`

```bash
git clone https://github.com/WEIHEWU/shizuku-sam.git
cd shizuku-sam
./gradlew :shell:assembleRelease :manager:assembleRelease
```

---

## 📄 License & Credits

- Built upon [rushiranpise/Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next) and [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku) under the [Apache License 2.0](./LICENSE).
- UI powered by [miuix-kotlin-multiplatform](https://github.com/miuix-kotlin-multiplatform/miuix) and [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass).
