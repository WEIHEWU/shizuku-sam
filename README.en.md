# Shizuku Sam (MaxHz Edition)

<p align="center">
  <b>Samsung One UI Performance Scheduler, Refresh Rate Controller &amp; Battery Health Manager built on a clean Shizuku-Next base</b><br>
  <sub>Stock Shizuku-Next Startup &amp; Watchdog Core · Miuix + Liquid Glass 5-Tab UI · Lightweight In-App Updater · Non-Root (ADB) &amp; Root</sub>
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | <a href="./README.en.md">English</a>
</p>

---

## 📌 Positioning

**Shizuku Sam (`v14.0.41-next`)** is rebuilt cleanly from upstream **[Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next)**:

- **Untouched Upstream Startup & Keep-Alive Core**: Preserves upstream wireless debugging discovery (`AdbMdns` / `AdbStarter` / `AdbStartWorker`), boot & direct-boot auto-start (`BootCompleteReceiver` / `LockedBootStartService`), Watchdog recovery (`WatchdogService`), and Wi-Fi reconnection logic intact.
- **Physically Debloated (~3.5 MB Release APK)**: Completely removes unused upstream `Modules`, `Labs`, Stealth Mode, auto-disable USB debugging, duplicate pairing accessibility service, TV/Watch remnants, and unneeded permissions/resources.
- **Decoupled Samsung One UI Enhancements**: All Samsung scheduling, adaptive high-Hz, battery protection, and per-app refresh rate features live in an isolated `moe.shizuku.manager.maxhz` package—never touching system DPI/resolution or the USB debugging switch.
- **Miuix + Liquid Glass UI**: Unified across all 5 tabs and modal dialogs using Miuix (`top.yukonga.miuix.kmp`) and tuned high-opacity frosted glass (`0.92` light / `0.90` dark dialog surfaces, `28dp` blur radius, `0.45` modal scrim) for crisp readability.

---

## ✨ Key Features

### 1. `Shizuku` · Wireless Debugging & Service Hub
- **Liquid Glass Hero Status Card**: Live service status, execution mode (Root / ADB / System), transport channel, UID, and one-tap Start / Restart / Stop controls.
- **Wireless Pairing & Launch Hub**: Direct wireless debugging launch, pairing wizard/dialog, Developer Options shortcut, USB ADB launch, Root launch, and PC ADB command copy.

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
- **Single Clear Accessibility Entry**: Only one entry appears in Android Accessibility Settings (**`Shizuku · 刷新率感知`**) for foreground app refresh-rate switching.
- **Presets & Custom Rules**: Quick presets (`10~120Hz`, `60Hz`, `10~60Hz`, `120Hz`), per-app min/max Hz configuration, streaming 120Hz developer-options helper, and LTPO calibration.

### 5. `Settings` · Startup, Appearance & Lightweight In-App Updates
- **Native Shizuku-Next Controls**: Start on boot, Watchdog service, default start method, Wait for Wi-Fi, Force Wireless Debugging, TCP mode, and persistent ADB port.
- **Appearance & Localization**: Light / Dark / System theme, Pure Black AMOLED mode, Material You dynamic color & custom accent palette, Simplified Chinese / Traditional Chinese / English.
- **Zero-Bloat GitHub Release Updater**: Built strictly on native `HttpURLConnection`, `org.json.JSONObject`, system `DownloadManager`, and `FileProvider`—manual check, 24-hour quiet startup check toggle, changelog dialog, and one-tap in-app download & install.

---

## 🔄 Upgrade & Installation

- **Package ID**: `moe.shizuku.privileged.api`
- **Version**: `v14.0.41-next` (`versionCode = 140041`)
- **Signing Certificate SHA-256**: `b286c0089231030f28025e44de1e019f8969dbc9859191949ce331c4902c35c2`
- **In-Place Upgrade**: Shares the exact package name and signing key with legacy `v13.8.x` (`140041` > `130854`), allowing direct overwrite without data loss:
  ```bash
  adb install -r releases/Shizuku-Sam-v14.0.41-next.apk
  ```
- Legacy `v13.8.x` commit history is preserved on the [`legacy-v13`](https://github.com/WEIHEWU/shizuku-sam/tree/legacy-v13) branch.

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
