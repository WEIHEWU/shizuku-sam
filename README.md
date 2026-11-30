# Shizuku Sam (MaxHz Edition)

<p align="center">
  <b>基于 Shizuku 的三星 One UI 性能调度、高刷控制与电池健康管理工具</b><br>
  <sub>Miuix 界面组件 · 底部毛玻璃悬浮导航 · 免 Root (ADB) 与 Root 双模驱动</sub>
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | <a href="./README.en.md">English</a>
</p>

---

## 📌 项目简介

**Shizuku Sam** 将原生 **Shizuku 特权服务** 与专为三星 Galaxy（One UI）定制的 **系统调度与硬件增强、后台与深度休眠、分应用刷新率规则** 整合为一体。

全应用（一级页面、二级页面、三级页面及所有弹窗）全面统一采用 **Miuix (`top.yukonga.miuix.kmp`) 界面组件体系**、**底部三栏毛玻璃悬浮导航（`Shizuku` · `性能硬件` · `应用规则`）**、**One UI 9 统一模态架构（二级/三级菜单 100% 弹窗浮层化 + 弹窗内平滑推入导航，主仪表盘与底部 Dock 永驻不闪烁）** 以及 **按需展开说明交互（默认单行极简主标题 + 长按单行展开/收起说明 + 顶部 `显示说明 / 隐藏说明` 胶囊开关）**。以下所有卡片名称、开关文案、按钮与二级页面均与当前 `v13.8.54` 真实界面逐字对应，并深度适配 **Samsung One UI 9 / Android 17**。

---

## 🚀 最新版本亮点 (`v13.8.54`)

1. **彻底修复手机重启后无线调试冷启动（有网重启 / 无网重启后再连 Wi-Fi）4 处断点 (`v13.8.54`)**：
   - **修复状态持久化误覆写与开机自启默认值**：将 `ShizukuSettings.isKeepStartOnBoot()` 默认值由 `false` 对齐为 `true`（与 Manifest 默认启用保持一致）；修复 `ShizukuSettings.setLastSettledState("STOPPED")` 误将 `LAST_SETTLED_STATE_RUNNING` 清零为 `false` 导致重启早期一次失败即被判定为“用户手动停止服务”的问题；并在 `ShizukuStateMachine` / `StartupCoordinator` 进入运行态时同步清零暂停标志；
   - **补齐 Direct Boot 解锁动态监听与 `ReconnectTrigger` 冷启动重连**：在 `ShizukuApplication` 中动态注册 `ACTION_USER_UNLOCKED` 与 `ACTION_USER_PRESENT` 接收器（解决 Android 8.0+ 静态 Receiver 收不到 `USER_PRESENT` 以及 Direct Boot 预启后解锁无回调的问题）；优化 `ReconnectTrigger` 在未解锁阶段先延迟不消耗防抖，解锁瞬间通过 `onUserUnlocked()` 立即补跑；
   - **修复 Android 17 下三星重启 3000ms 延迟失效与 `AdbStartWorker` 同步入队防打断**：`AdbStartWorker` 首次缓冲延迟改为检测 `adb_wifi_enabled == 0`（避免 Android 17 上 `isAdbEnabled()` 恒为 `true` 导致跳过延迟）；`enqueue()` 改为同步入队且对已处于 `RUNNING` 状态的 Worker 严格使用 `ExistingWorkPolicy.KEEP` 防止多重开机唤醒互相打断 15 秒 mDNS 扫描；
   - **强化多路兜底与诊断日志**：`WatchdogWorker` 升级 `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` 并补齐前台豁免与冷启动兜底，`HomeActivity` 补齐 `ADB` 模式进主页兜底自启，并在 `StartupCoordinator` 记录 `BOOT_RECEIVER` / `UNLOCK_WAKE` / `RECONNECT_DEFER` / `WORKER_ENQUEUE` / `WORKER_START` 全链路诊断事件。
2. **彻底修复无线调试重启自启与断 Wi-Fi 重连自动连接闭环 (`v13.8.53`)**：
   - **还原上游 `AdbStartWorker` 无线自启闭环与网络约束**：移除阻断后台自启的 `allowEnableWifi` 死锁与 `StartupCoordinator` 3 次永久硬阻断；恢复三星 One UI 首次缓冲（`3000ms`）、`maxSamsungResets = 4` 防重置重试、`15s` mDNS 超时回环兜底、`finally` 可靠注销 `ContentObserver`、`FOREGROUND_SERVICE_TYPE_SPECIAL_USE` 与 `Result.retry()` 退避重连；修正 `EnvironmentUtils.isWifiRequired()` 实时校验本地 `127.0.0.1` 端口，端口未开时为 Worker 补齐 `NetworkType.CONNECTED` 约束；
   - **移植上游 `ReconnectTrigger` 网络重连监听**：在 `ShizukuApplication` 注册 `ConnectivityManager.registerDefaultNetworkCallback`，在断 Wi-Fi 后重新连接或无 Wi-Fi 开机后稍后接入 Wi-Fi 时自动触发服务拉起，并在服务运行态补回被断网清零的 `adb_wifi_enabled = 1`；
   - **对齐 `WatchdogService`、`BootCompleteReceiver`、`AndroidManifest.xml` 与设置页开机自启**：看门狗移除 3 次上限并补齐冷却期延迟补跑与 `60s` 稳定清零；清单与接收器补齐 `USER_PRESENT`、`MY_PACKAGE_REPLACED`、`QUICKBOOT_POWERON`、`ACCESS_WIFI_STATE` 及 WorkManager `SystemForegroundService`（`shortService|specialUse`），完整保留 Root 8 次 `su` 重试开机自启；修复开启「开机自启」时误将 `ADB` 模式覆盖为 `ROOT` 及禁用接收器的问题，并彻底清除全部 `ADB_ENABLED` 写入（严守不修改 USB 调试开关）。
3. **紧跟上游 `ShizukuPlus` (`13.7.0.r3460`) 恢复无 Wi-Fi / 离线无线调试启动 (`v13.8.52`)**：
   - **恢复启动前 `tcpip:5555` 切换与无线 TLS 兜底重发现**：在 `AdbStarter.startAdb()` 启动 `shizuku_server` **之前**（杜绝重启 `adbd` 误杀 `uid 2000` 服务），通过 `uid 2000` 会话预设 `adb_allowed_connection_time=0` 并切换 `adbd` 至持久 `127.0.0.1:5555`，使免 Root 无线调试在关闭 Wi-Fi / 纯流量环境下依然可一键直启；若 `5555` 未开放则自动回退 Root 兜底或通过 `AdbMdns` 重发现无线 TLS 端口，彻底避免 `ECONNREFUSED`；
   - **同步上游 `getLiveAdbTcpPort()` (`3ba8a3f`) 消除重启后假阳性**：新增 `EnvironmentUtils.getLiveAdbTcpPort()` 仅读取实时 `service.adb.tcp.port`，并在 `HomeActivity`、`AdbStartWorker`、`StartWirelessAdbViewHolder`、`EnvironmentUtils.isWifiRequired()` 中替换读取残留 `persist.adb.tcp.port` 的旧路径，避免手机重启后误直连已关闭的 `5555` 端口；
   - **同步上游开机 / 空闲自动开放 `5555` (`d997818`) 与 Android 17 / Device Owner 安全写入 (`81acaaf`)**：在 `BootCompleteReceiver` 与 `HomeActivity.checkServerStatus()`（未运行 `uid 2000` 服务时）自动异步恢复 TCP `5555`；`EnvironmentUtils.putGlobalIntSafely/putGlobalLongSafely()` 兼容 Device Owner 与 Android 17 权限收紧；`AdbStartWorker` 启动前多次轮询 `127.0.0.1:5555`，离线自启更稳健；主页运行状态胶囊自动同步显示当前版本号。
4. **主页运行状态蓝色胶囊动态显示当前应用版本号 (`v13.8.51`)**：
   - 将 `HomeGlassScreen.kt` 主页状态卡片右上角蓝色/绿色状态胶囊（`• ADB · v...` / `• Root · v...`）由静态读取底层服务协议号（`v13.7`）改为动态绑定 `BuildConfig.VERSION_NAME`，确保此后每次版本迭代自动同步展示当前最新版本号；下方「服务版本」瓷砖继续保留显示底层协议号（`v13.7`），兼顾版本直观展示与第三方客户端协议兼容性。
5. **修复真机日志捕捉到的 Direct Boot `WorkManager` 崩溃与 `MaxHzService` 6 小时超时闪退 (`v13.8.50`)**：
   - **修复解锁后触发 `WorkManager is not initialized properly` 崩溃**：在 `ShizukuApplication.kt` 实现 `Configuration.Provider` 按需初始化，并在 `AndroidManifest.xml` 移除默认 `WorkManagerInitializer`，避免 `directBootAware` 进程开机预启动后解锁时 `WatchdogService` / `HomeActivity` 调用 `WorkManager` 崩溃；同时为 `ShizukuReceiverStarter.cancelAdbStart()` 增加安全捕获；
   - **彻底消除 `MaxHzService` `ForegroundServiceDidNotStopInTimeException` 6 小时强制闪退**：将常驻服务 `MaxHzService` 的前台服务类型由 Android 15–17 严格限时 6 小时的 `dataSync` 迁移至 `specialUse`（同步更新 Manifest 声明、`PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 属性与 `startForeground()` 类型参数）。
6. **修复 Root 启动未实际打开 `127.0.0.1:5555` 导致停用 Root 后无 Wi-Fi 无法离线无线启动的根因 (`v13.8.49`)**：
   - **修复 `AdbStarter.enableAdbTcp()` 中 `libsu` 命令被拆行失效的 Bug**：修复 `Shell.cmd(*arrayOf("setprop", ...))` 将单个命令拆成多行无效 Shell 指令导致 `service.adb.tcp.port` / `persist.adb.tcp.port` / `adb.network.port` 及 `adbd` 重启全部失败的问题，改为完整整行 Shell 指令执行；
   - **补齐 `adbd` 重启与真实端口开放校验及防取消异步执行**：写入 TCP `5555` 属性并执行 `setprop ctl.restart adbd` 后轮询等待端口开放，未开放时自动执行 `stop adbd` / `sleep 0.2` / `start adbd` 二次拉起，并将 Root 启动后的 `AdbStarter.enableAdbTcpAsync()` 迁移至进程级作用域，避免 `StarterActivity` 350ms 自动关闭取消配置任务；
   - **写入真实 `TCP_ENABLE` 诊断记录**：将 `5555` 开放状态、属性写入及 `adbd` 状态写入 `StartupCoordinator` 诊断日志，便于在设置「系统环境与连接诊断」中核验。
7. **彻底解决 Android 17 无线调试启动后 `Waiting for service...` 18 秒超时问题 (`v13.8.48`)**：
   - **停止在拉起服务后重启 `adbd`**：移除 `AdbStarter.startAdb()` 在执行 `Starter.internalCommand` 之后触发 SELinux 拒绝的 `shell:setprop ... 5555`、`adbClient.command("tcpip:$tcpPort")` 以及 1.5s 后异步调用的 `enableAdbTcp(5555)`，防止 `adbd` 重启时将刚启动且同处 `adbd` cgroup 中的 `uid 2000` `shizuku_server` 直接杀掉；
   - **`enableAdbTcp(5555)` 收敛为严格仅 Root 可用并防误杀**：`AdbStarter.enableAdbTcp()` 改为仅通过 `su` 执行且在检测到 `uid == 2000` ADB 模式服务运行时直接跳过；`HomeActivity.checkServerStatus()` 亦仅在 Root 服务（`uid == 0`）就绪时才允许配置持久 `5555`；
   - **对齐上游 `starter.cpp` / `Starter.kt` / `ShizukuService` Android 17 兼容性**：`starter.cpp` 子进程忽略 `SIGHUP/SIGPIPE/SIGTERM/SIGQUIT/SIGTSTP` 并为全 UID 调用 `switch_cgroup()`；`Starter.internalCommand` 前置 `LD_LIBRARY_PATH=$nativeLibDir`；修复 `ShizukuService.attachApplication()` 漏掉 `Android17Compat.grantRuntimePermission()` 导致 Android 17 上 Manager 回调异常的问题。
8. **修复无线调试连接成功后切换 `tcpip:5555` 报 `ECONNREFUSED` 及启动弹窗底部按钮截断问题 (`v13.8.47`)**：
   - **优先在已建立的无线调试连接上拉起服务**：修复 `AdbStarter` 先断连切 `5555` 再等待重连导致在三星 One UI 9 上因 `adbd` 端口重分配而报错 `ECONNREFUSED` 的问题——改为先在当前无线端口执行 `Starter.internalCommand` 完成启动，再设置 `service.adb.tcp.port`、`persist.adb.tcp.port` 与 `adb.network.port` 并切换 `tcpip:5555`；
   - **同步上游 `ShizukuPlus` (`a6e5b3d3`) 自动开放 `5555` 机制**：在 Root 启动、ADB 启动以及主页服务就绪检查时自动通过特权通道配置 `5555` TCP 属性并兼容三星 `adbd` 重启，并在开机 Root 脚本内持久化 `5555` 属性，确保停用 Root 或离线/无 Wi-Fi 环境下随时秒启；
   - **修复启动弹窗底部按钮被隐藏/截断的排版问题**：扩大启动弹窗最大高度至屏幕高度 `78%`（横屏 `86%`）、报错时自动收敛日志区域并恢复外层容器垂直滚动，确保「重试 5555」「开发者选项」「重试」「复制日志」按钮完整清晰可见。
9. **100% 严格对齐上游 `ShizukuPlus` 无线调试启动与停止状态流 (`v13.8.46`)**：
   - **主页后台 `AdbMdns` 端口预发现与启动流程对齐上游**：进入主页即后台监听 `TLS_CONNECT` 端口；点击「无线调试启动」时按上游顺序写入 `adb_allowed_connection_time = 0L`（不再在探测前提前写入 `adb_wifi_enabled = 1`），并依次检查本地 `127.0.0.1` 回环、主页预发现端口及 `getAdbTcpPort()`，命中即直连 `StarterActivity`，残留非 `tcpMode` 的 TCP 端口自动 `stopTcp()` 后开启搜寻；
   - **对齐上游无阻断权限模型与开机脚本**：将 `LocalNetworkGate` 调整为与上游 `LocalNetworkPermission` 一致的完全非阻断模式，同时还原 `RootBootScriptHelper` 移除非上游 `adb.tcp.port` 的 `setprop` 注入；
   - **对齐上游与 `v13.8.41` 停止服务卡片**：手动点击「停止服务」取消后台工作任务后，主状态卡片直接恢复干净的「`未运行 · 待激活`」。
10. **修复无 Wi-Fi（纯流量/离线 `5555`）启动失败与 Root 手动停止后被强制重启的问题 (`v13.8.45`)**：
   - **恢复 `v13.8.41` 无无线网络极速启动体验**：修复 `AdbPortProber` 在无 Wi-Fi 仅开启 5G/4G 时误抓蜂窝接口 IP 探测、端口探测排序及过期负缓存导致无法直接命中 `127.0.0.1:5555` 的问题，恢复「`5555` 优先 + 纯回环零阻塞直连」；
   - **还原 `AdbStarter` / `AdbMdns` / `StarterActivity` / `AdbStartWorker` 回环主线**：`TLS_CONNECT` 与 `tcpip:5555` 切换严格固定走 `"127.0.0.1"` 重试（不再因 `adbd` 重启间隙误漂移到非回环网卡或蜂窝 IP 导致 18 秒超时），并将 `AdbStartWorker` 的 `5555` 快速通道置于所有网络与协调器门控之前；
   - **修复 Root 启动后点击「停止服务」被强制拉起的问题**：在 `HomeActivity` 手动停止路径统一通过 `performManualStopService()` 置位 `rootAutoStartAttempted = true`、停止状态与状态机 `STOPPING`，取消后台重连并移除 `checkServerStatus()` 中重复清零逻辑及补齐运行态判断。
11. **对齐上游 `ShizukuPlus` / `Shizuku-Next` 无线调试配对与 mDNS 发现 (`v13.8.44`)**：
    - 移除 `AdbMdns` 在 Android 14+ 使用 `context.mainExecutor` 时触发 `NetworkOnMainThreadException` 导致「正在搜索无线调试服务」永远卡死的缺陷；补齐 `resolveQueue` 串行队列、三层 `isDeviceAddress` 本机校验、`127.0.0.1` 优先配对顺序及分屏/小窗生命周期兼容。
12. **启动弹窗重构与系统兼容增强 (`v13.8.42` ~ `v13.8.43`)**：
    - 解除前台过度硬拦截，重构自适应高度「启动程序」弹窗与 18 秒超时失败态，将 `targetSdk` 收敛至 `36`（保留 `compileSdk 37`），新增「系统环境与连接诊断」日志导出与游戏名单离线配置。
13. **核心稳定性与系统级增强 (`v13.8.24` ~ `v13.8.41`)**：
    - **Root 开机自启与 Watchdog 自愈 (`v13.8.41`)**：优化开机初期 `su` 守护进程就绪重试（最多 8 次）、`BootCompleteReceiver` `goAsync()` 异步保障与服务自愈拉起；
    - **系统安全护栏与瞬时交互 (`v13.8.27` ~ `v13.8.40`)**：全链路钛金属液态玻璃视觉与 0ms 即时主题切换、已授权应用 0ms 秒开管理、无障碍服务常驻保活、杜绝误改系统 DPI/分辨率及自动重开 USB 调试。

---

## ✨ 真实界面与二级页面完整对照

### 一、Tab 1：`Shizuku`（无线配对启动与特权服务通道）

1. **主状态卡片 (`Shizuku Sam`)**
   - **未运行（`待激活`）**：显示当前无线调试环境或本地配对端口状态，底部提供 **`无线调试启动`** 按钮。
   - **运行中（`Root / ADB · v13.x`）**：三格磁贴展示 **`服务版本`**、**`运行模式`（`ROOT 模式` / `ADB 模式`）**、**`已授权应用`**，并提供三个操作按钮：
     - **`管理已授权应用 (N 个已授权)`**：进入应用授权管理列表。
     - **`终端 (rish)`**：导出 `rish` 脚本，在终端应用中直接使用高权限 Shell。
     - **`停止服务`**：弹出 Miuix `WindowDialog` 确认弹窗安全停止 Shizuku 服务。
2. **`无线调试配对`（服务未运行时显示）**
   - **`免输入自动配对`**：开启无障碍服务，弹出配对码时自动输入完成配对。
   - **`无线调试配对向导`**：查看配对步骤教程或手动输入 6 位配对码。
   - **`开发者选项`**：直达系统设置，开启「无线调试」以启动服务。
3. **`更多启动方式`（服务未运行时显示）**
   - **`通过 Root 启动`**：适用于已获取 Root 权限设备，免电脑免 Wi-Fi 一键直启。
   - **`连接电脑启动`**：手机通过 USB 连接电脑，在命令行运行脚本激活。
4. **`管理与备用通道`（服务运行中时显示）**
   - **`重连调试`**（仅 ADB 模式显示）：重新扫描本地回环无线调试端口并刷新 ADB 令牌连接。
   - **`通过 Root 重新启动`**：切换为 Root 权限模式运行服务。
   - **`电脑端 ADB 启动命令`**：在电脑终端直接运行 `adb` 脚本激活。

---

### 二、Tab 2：`性能硬件`（系统调度与硬件增强）

#### 1. `调度档位`（三档点亮式胶囊）
- **`系统默认`（`日常均衡`）**：恢复官方标准调度与自适应刷新率，清除所有额外脚本与限频，日常稳定均衡。
- **`省电自适应`（`续航优先`）**：开启系统轻度省电限制，但解锁 120Hz 高刷自适应 + 快速休眠，耗电极低且滑动丝滑。
- **`游戏满血`（`满血释放`）**：锁定 CPU/GPU 满血性能调度与极速触控响应，放宽刷新率限制，游戏满帧不降频。

#### 2. `硬件与体验增强`
- **`旁路供电 (游戏直供电)`**：边充边玩绕过电池直接为主板供电，机身不发热、保护电池寿命（需连接支持 PPS 协议的充电器且电量 ≥ 20%）。
- **`充电上限保护 (80% / 75%)`**（带 `调参 ›` 标签）：
  - 右侧开关直接启停充电保护；
  - 点击此行弹出 Miuix `WindowDialog` 顶层弹窗：内置 **`80/75 日常`**、**`85/80 均衡`**、**`90/85 出行`** 三档快捷预设，支持手动输入 **`充电上限 (%)`** 与 **`恢复充电 (%)`**，以及 **`恢复默认`** 与 **`应用并开启`**。
- **`游戏自动高刷加速`**（带 `选游戏 ›` 标签，点击进入二级页面 **`游戏模式切换`**）：
  - **`游戏模式自动切换`**：主开关 **`启用游戏自动切换`**，识别前台游戏自动接管高刷与性能，离开即刻按进入前的快照还原日常模式。
  - **`默认进游戏目标模式`**：可选 **`系统默认`** / **`省电自适应高刷`** / **`游戏性能模式`**（作为未单独指定游戏的全局默认档位）。
  - **`切到后台保持时间`**：可选 **`30 秒`** / **`60 秒 (推荐)`** / **`120 秒`**。
  - **`游戏名单`（支持离线配置、按包名手动添加与每游戏独立档位）**：
    - 即使 Shizuku / Root 服务未启动，也可直接打开应用选择器、按应用名或包名搜索、通过 **`包名添加`** 手动添加包名并配置独立档位（服务就绪后自动生效）；
    - 提供 **`+ 添加游戏`**、**`包名添加`**、**`添加到快捷栏`**（添加系统「游戏模式」快捷磁贴）、**`清空名单`** 按钮；
    - 已添加的每款游戏右侧均带有独立模式胶囊（**`系统默认 ▾`** / **`性能模式 ▾`** / **`省电高刷 ▾`**），点击可为该游戏单独指定：
      1. **`跟随全局默认`**
      2. **`系统默认 (解除省电限频·不发热)`**（适合日常开「省电自适应」时玩轻中度游戏，仅解除省电 CPU 70% 限频，不强开满血、不发热）
      3. **`游戏性能模式 (满血释放)`**（适合大型重度游戏）
      4. **`省电自适应高刷 (省电+120Hz)`**（适合超轻度休闲游戏）
- **`实时 FPS 帧率浮窗`**：在屏幕左上角显示 SurfaceFlinger 纳秒级零延迟实时帧率与功耗。
- **`户外高亮模式`**：强光或阳光直射下临时突破常规亮度上限，阳光下清晰可见。
- **`电池运行信息与健康度`**（带 `实时直读` 标签）：点击弹出 Miuix `WindowDialog` 顶层可滚动弹窗，实时读取电量、温度、充电状态、电流、电压、循环数、三星原厂健康度等硬件信息，支持 **`刷新数据`**。
- **`应用冷启动加速与清理`**（点击进入二级页面 **`应用启动加速`**）：
  - 卡片 1 **`ART 机器码预编译加速`**（`v13.8.7` 方案 A 体验升级，支持后台前台服务 + 通知栏/状态栏实时变动进度条 + WakeLock 防杀保活）：提供四个操作按钮——
    - **`自选应用编译`**（`v13.8.10` 方案 A 顶部分栏升级）：弹出应用挑选窗口，顶部采用 One UI 9 风格分段选择器（Segmented Tabs）划分 **`⚡ 未编译 (N)`** 与 **`✅ 已编译 (M)`** 双分类标签页，支持防误触与独立勾选；自由选择 **`热点极速 (默认推荐)` (`speed-profile`)**、**`全量编译` (`speed`)** 与 **`重置缓存` (`--reset`)**，精准区分 **`用户 (N)` / `全部 (N)` / `系统 (N)`**，展示应用真实图标与已编译状态徽标，弹窗支持点击 **`转到后台`**；
    - **`优化系统与桌面`**：对桌面 Launcher、SystemUI 及核心系统组件执行热点极速优化，桌面滑动与手势即刻丝滑；
    - **`全部应用极速优化`**：对全机已安装应用批量执行热点极速优化，彻底告别冷启动等待；
    - **`清除编译缓存`**：清除已生成的机器码编译缓存，恢复系统默认初始状态。
  - 卡片 2 **`应用缓存与空载进程清理`**：点击 **`立即清理释放`**，执行 `pm trim-caches` 与 `am kill-all` 释放应用临时缓存与后台空载进程。

#### 3. `后台与深度休眠`
- **`后台进程休眠（墓碑）`**：启用 Android 原生 Freezer 冻结后台缓存进程，防止偷跑 CPU。
- **`熄屏深度休眠参数`**（带 `调参 ›` 标签，点击进入二级页面 **`熄屏深度休眠`**）：
  - 主开关 **`开 / 关`**；
  - 维护设置：**`无需维护`** 开关（节省最多的电池）+ **`初始维护窗口间隔`** 滑动条（`10 分钟 ~ 120 分钟`）；
  - **`管理电池使用`** 卡片：包含 **`检查当前待机状态`**、**`待机异常唤醒排查`**、**`后台保护名单`**、**`最近待机记录`**、**`管理电池使用量`** 五项入口。
- **`限制后台自启`**：拦截后台广播偷起常驻服务与链式关联互拉，保持后台纯净。
- **`限制后台定位`**：将后台应用定位请求间隔限制为 30 分钟，降低待机耗电。
- **`限制扫描与同步`**：关闭后台隐式 Wi-Fi / 蓝牙 / 附近设备扫描与无用同步。

#### 4. `系统维护与拓展`
- **`强制所有应用分屏/小窗`**：解除窗口限制，让所有应用均支持分屏与多任务悬浮小窗。
- **`待机异常唤醒排查`**（点击进入二级页面）：
  - 提供 **`启用待机异常护栏`** 主开关、**`开始扫描`**（读取耗电、闹钟与待机桶排行生成异常候选建议，支持 **`一键添加建议项`**）以及 **`护栏名单`** 管理，精准抑制后台唤醒锁与过度闹钟。
- **`极客实验室`**（点击弹出三项工具菜单）：
  - **`解除受限设置`**：通过特权指令直接开启 `ACCESS_RESTRICTED_SETTINGS`，解除 Android 13+ 无障碍「受限设置」拦截；
  - **`后台保活白名单`**（进入 **`后台保护名单`** 页面）：支持按 **`全部` / `用户应用` / `系统应用`** 筛选与搜索，逐应用开关 Doze 白名单保护或后台限制；
  - **`系统环境快速诊断`**：一键检查核心特权通道、无障碍服务与旁路供电硬件节点支持状态。
- **`恢复系统默认`**：一键清除所有已生效的调度、省电、刷新率及系统调优设置，完全交回官方系统默认接管。
- **`使用手册与帮助`**：查看工作原理、使用指南与排错说明。

---

### 三、Tab 3：`应用规则`（分应用刷新率规则）

1. **`前台感知与即时切换`**：基于无障碍服务实时检测前台活动应用并瞬时切换对应规则（显示 `服务运行中` 或 `服务未开启 (功能锁定)`，未开启时提供 **`前往开启无障碍`** 按钮）。
2. **`常用场景预设`（2×2 点亮式胶囊）**
   - **`日常自适应` (`10~120Hz`)**
   - **`视频节能` (`60Hz`)**
   - **`阅读护眼` (`10~60Hz`)**
   - **`游戏极速` (`120Hz`)**
3. **`应用规则设定`**
   - **`点击选择目标应用`**：从已安装应用中选择目标应用；
   - **`自适应刷新率`** 开关：开启时在最低与最高刷新率区间动态调节，关闭时锁定在最高刷新率固定输出；
   - **`最高刷新率`**（Miuix `WindowDropdownPreference` 顶层下拉菜单）：`120Hz` / `90Hz` / `60Hz` / `48Hz`；
   - **`最低刷新率`**（自适应开启时显示）：`60Hz` / `48Hz` / `30Hz` / `24Hz` / `10Hz`；
   - **`保存此规则`** / **`删除此规则`**。
4. **`已生效的应用规则 (N)`**：展示所有已配置应用的刷新率区间标签，支持点击回填编辑、单条 `✕` 删除或 **`清空全部规则`**。
5. **`高刷进阶与功耗校准`**
   - **`为什么抖音等流媒体锁定 60Hz？`**：点击 **`前往开发者选项`**，跳转开发者选项并配合无障碍自动滑动至底部「更多设置」开启「`Disable app compatibility policies`（停用应用兼容性策略）」，解锁流媒体 120Hz 高刷。
   - **`LTPO 自适应降频校准`**：点击 **`激活自适应降频`**，激活 1Hz~120Hz 硬件级自适应，清理残留锁频，降低桌面与应用静止功耗。

---

### 四、快捷设置磁贴与右上角「设置」

- **系统通知栏快捷设置磁贴（Quick Settings Tiles）**：
  - **`游戏模式` 磁贴**：在通知栏一键切换 `系统默认` / `省电自适应` / `游戏满血`。
  - **`户外模式` 磁贴**：在通知栏一键开关户外最高物理亮度。
- **右上角 `设置` 页面 (`SettingsGlassScreen`)**：
  - **`启动与服务常驻`**：`开机启动（root）`、`Watchdog 守护服务`、`无线启动后保留 ADB TCP 模式`、`ADB TCP 端口`。
  - **`界面外观与主题`**：`深色主题`（跟随系统 / 始终开启 / 始终关闭）、`黑色夜间主题`（纯黑色主题）、`使用系统主题颜色`（Android 12+）。
  - **`语言与国际化`**：支持跟随系统、简体中文、繁體中文、English 等多语言切换。
  - **`更新与系统诊断`**：提供 `检查更新`、`启动时自动检查更新` 以及 `系统环境与连接诊断`（查看本地网络权限状态、实际连接 `host:port`、端口探测、状态机与重连计数，并支持一键复制诊断日志）。

---

## 📦 本地构建

- **JDK**：Java 21
- **Android SDK**：`compileSdk 37` / `targetSdk 36` / `minSdk 26`

```bash
git clone https://github.com/WEIHEWU/shizuku-sam.git
cd shizuku-sam
./gradlew :manager:assembleRelease
```

---

## 📄 开源许可与致谢

- 本项目基于 [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku) 深度扩展开发，遵循 [Apache License 2.0](./LICENSE)。
- 界面组件采用 [miuix-kotlin-multiplatform](https://github.com/miuix-kotlin-multiplatform/miuix) 与 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)。
