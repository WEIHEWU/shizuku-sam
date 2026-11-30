# Shizuku Sam (MaxHz Edition)

<p align="center">
  <b>基于纯净 Shizuku-Next 底座的三星 One UI 性能调度、高刷控制与电池健康管理工具</b><br>
  <sub>原生 Shizuku-Next 启动与保活核心 · Miuix + 液态玻璃 5 栏 UI · 轻量应用内更新 · 免 Root (ADB) 与 Root 双模驱动</sub>
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | <a href="./README.en.md">English</a>
</p>

---

## 📌 项目定位

**Shizuku Sam (`v14.0.41-next`)** 以干净的上游 **[Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next)** 为唯一底座重新构建：

- **上游核心启动与保活链路零侵入**：完整保留上游原生无线调试发现（`AdbMdns` / `AdbStarter` / `AdbStartWorker`）、锁屏/开机自启（`BootCompleteReceiver` / `LockedBootStartService`）、看门狗保活（`WatchdogService`）与断网重连逻辑，确保首次连接 Wi-Fi 配对后重启/断网重连与上游一样稳定。
- **彻底物理精简上游冗余**：完全物理移除 `Modules`、`Labs`、隐身模式、自动关闭 USB 调试、重复的配对无障碍服务、TV/Watch 残留组件与无用权限/资源，Release APK 精简至 **~3.5 MB**。
- **完全解耦的三星定制增强**：所有三星 One UI 专属高刷、省电自适应、硬件与电池管理能力均位于独立包 `moe.shizuku.manager.maxhz`，绝不修改系统 DPI / 分辨率，绝不触碰 USB 调试开关。
- **Miuix + 液态玻璃视觉体系**：全应用 5 栏页面与所有模态弹窗统一采用 Miuix (`top.yukonga.miuix.kmp`) 与液态玻璃高遮蔽磨砂材质（弹窗浅色 `0.92` / 深色 `0.90` 不透明度、`28dp` 高斯模糊与 `0.45` 模态遮罩），兼顾通透质感与文字清晰可读性。

---

## ✨ 核心功能一览

### 1. `Shizuku` · 无线调试与特权服务中枢
- **Hero 状态主卡**：实时展示运行状态、启动模式（Root / ADB / System）、传输通道与 UID，一键启动 / 重启 / 停止服务。
- **无线调试配对与启动**：内置无线调试一键启动、配对码配对入口、直达系统「无线调试」页面、USB ADB 启动、Root 启动与电脑端 ADB 启动命令复制。

### 2. `应用` · 精简应用授权管理
- **3 档直观筛选**：`全部` / `已授权` / `未授权` 一键切换，配合实时搜索与「显示系统应用」开关。
- **快速授权切换**：支持单行开关直接授予或撤销 Shizuku 特权，并支持生物识别 / 锁屏验证保护永久授权。

### 3. `性能硬件` · 三星 One UI 调度与硬件增强
- **三档性能调度（含 LTPO 高刷解锁）**：
  - **`系统默认`**：恢复三星原厂调度与自适应刷新率；
  - **`省电自适应`**：开启系统轻度省电同时解锁 **120Hz 高刷自适应 + 快速休眠**（不改分辨率/DPI）；
  - **`游戏满血`**：释放 CPU/GPU 性能调度与高触控响应。
- **电池保护与硬件直控**：
  - **旁路供电（游戏直供电）**：边充边玩绕过电池直接供电，降低发热保护电池寿命；
  - **充电上限保护**：支持 `80/75`、`85/80`、`90/85` 预设与自定义充停/复充阈值；
  - **电池运行信息与健康度**：实时读取电量、温度、电流、电压、循环次数与原厂健康度；
  - **游戏自动高刷加速**：识别前台游戏自动切换目标档位/旁路供电/温控策略，退出自动恢复；
  - **实时 FPS 帧率浮窗** & **户外高亮模式**（均附带系统通知栏快捷磁贴）。
- **ART 预编译与后台深度休眠**：
  - **ART 机器码预编译**：支持系统核心与桌面极速编译、自选应用（`speed-profile` / `speed`）及全量用户应用后台前台服务预编译与缓存清理；
  - **后台与深度休眠**：支持 Android 原生进程墓碑冻结（Freezer）、熄屏深度 Doze 维护窗口调参、待机异常唤醒扫描与护栏、限制后台自启/定位/扫描及 Doze 白名单管理。

### 4. `应用规则` · 分应用刷新率规则
- **单一清晰无障碍入口**：系统无障碍列表中仅保留 1 个服务——**`Shizuku · 刷新率感知`**，实时感知前台应用并瞬时切换刷新率区间。
- **常用场景预设**：内置 `日常自适应 (10~120Hz)`、`视频节能 (60Hz)`、`阅读护眼 (10~60Hz)`、`游戏极速 (120Hz)` 快捷预设及自定义规则编辑。
- **进阶高刷引导**：支持一键跳转并自动定位开发者选项解锁流媒体 120Hz，以及 LTPO 硬件级自适应降频校准。

### 5. `设置` · 启动保活、外观与轻量化应用内更新
- **原生启动与保活配置**：开机自启、Watchdog 看门狗守护、默认启动方式、等待 Wi-Fi、强制无线调试、TCP 模式与端口持久化等 100% 直连 `Shizuku-Next` 原生 API。
- **外观与多语言**：支持浅色 / 深色 / 跟随系统、纯黑 AMOLED 主题、系统动态取色（Material You）与自定义强调色、简中 / 繁中 / English 切换。
- **轻量化 GitHub Release 检查更新**：零第三方网络大库（纯原生 `HttpURLConnection` + `org.json` + 系统 `DownloadManager` + `FileProvider`），支持手动检查更新、启动静默检查（24 小时节流）、更新日志预览与一键应用内下载安装。

---

## 🔄 升级与安装说明

- **包名**：`moe.shizuku.privileged.api`
- **版本号**：`v14.0.41-next` (`versionCode = 140041`)
- **签名证书 SHA-256**：`b286c0089231030f28025e44de1e019f8969dbc9859191949ce331c4902c35c2`
- **无缝覆盖升级**：与旧版 `v13.8.x` 保持完全一致的包名与签名密钥，且 `versionCode`（`140041` > `130854`）严格递增，可直接覆盖安装保留原有配置与授权数据：
  ```bash
  adb install -r releases/Shizuku-Sam-v14.0.41-next.apk
  ```
- 旧版 `v13.8.x` 历史代码已完整归档备份在远程 [`legacy-v13`](https://github.com/WEIHEWU/shizuku-sam/tree/legacy-v13) 分支。

---

## 📦 本地构建

- **JDK**：Java 21
- **Android SDK**：`compileSdk 37` / `minSdk 24`

```bash
git clone https://github.com/WEIHEWU/shizuku-sam.git
cd shizuku-sam
./gradlew :shell:assembleRelease :manager:assembleRelease
```

---

## 📄 开源许可与致谢

- 底层架构基于 [rushiranpise/Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next) 与 [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)，遵循 [Apache License 2.0](./LICENSE)。
- 界面组件采用 [miuix-kotlin-multiplatform](https://github.com/miuix-kotlin-multiplatform/miuix) 与 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)。
