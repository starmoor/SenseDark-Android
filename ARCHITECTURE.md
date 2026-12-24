# SenseDark (Android) Architecture

SenseDark for Android（光感深色 Android 版）是一款基于环境光传感器（lux）自动切换系统深浅色主题的 Kotlin + Jetpack Compose 应用（`minSdk 28` / `compileSdk 36`），支持 **Shizuku（免 Root）** 与 **Root（Magisk / KernelSU / APatch）** 双特权后端。

## 1. 模块与组件定位

| 目录 / 文件 | 职责 |
| :--- | :--- |
| `SenseDarkApp.kt` | `Application` 入口，配置 `libsu` `Shell` 默认构建器与全局上下文（Shizuku 监听在 `MainViewModel` 与 `ShizukuController` 按需初始化） |
| `ui/MainActivity.kt` | 单 Activity 宿主（同时响应 `QS_TILE_PREFERENCES` 长按磁贴直达配置） |
| `ui/MainViewModel.kt` | UI 状态聚合（DataStore `SenseDarkPrefs` + 内存 `RuntimeState`）与用户意图分发 |
| `ui/SenseDarkScreen.kt` | 顶层 `Scaffold` / `TopAppBar`、MIUI/Android 9 长截屏兼容 `ScrollView` 壳与弹窗编排 |
| `ui/StatusAndBackendCards.kt` | 实时状态卡（`HeroStatusCard` + `HysteresisBar`）、权限与保活卡（`BackendAndBackgroundCard`）、退出卡 |
| `ui/ConfigurationCard.kt` | 阈值、防抖、采样间隔、省电策略与恢复默认配置卡 |
| `ui/SettingComponents.kt` | 通用控件（`SliderSettingItem`、`CompactSegmentedSelector`、`SwitchSettingItem`）、诊断卡片与关于/语言弹窗 |
| `ui/theme/Theme.kt` | Material 3 主题与动态色封装 |
| `engine/AmbientDecisionEngine.kt` | 纯 Kotlin 滞回/防抖/手动暂停/省电/系统定时礼让决策状态机（附单测 `AmbientDecisionEngineTest.kt`） |
| `service/SenseDarkService.kt` | 后台核心服务：驱动传感器、订阅系统广播与 `ui_night_mode` 变更、执行切换、支持可选静默前台服务及 `dumpsys` 状态/指标（`metrics`）转储 |
| `service/LightSensorMonitor.kt` | `SensorManager` 环境光传感器（`TYPE_LIGHT`）订阅与采样节流 |
| `service/SenseDarkTileService.kt` | 下拉快捷设置磁贴（短按启停、长按进设置） |
| `service/BootReceiver.kt` | 监听 `BOOT_COMPLETED`，按 `startOnBoot` 与 `enabled` 决定是否开机拉起服务 |
| `root/PrivilegedSystemController.kt` | 权限后端统一调度（Auto 优先 Shizuku，回退 Root），执行主题切换与 Doze 白名单优化 |
| `root/RootSystemController.kt` | 基于 `libsu` 的 Root shell 执行器（`cmd uimode night` 优先，失败回退 `settings put secure ui_night_mode`） |
| `shizuku/ShizukuController.kt` & `ShizukuShellService.kt` | Shizuku 权限探测与 AIDL `ISenseDarkShellService` 绑定执行 |
| `data/SenseDarkPrefs.kt` & `PrefsRepository.kt` | DataStore 偏好 Schema、参数范围常量（与 `../ios/SDCommon.h` 对齐）及读写仓库 |
| `data/RuntimeState.kt` | 进程内 `StateFlow<SenseDarkSnapshot>` 实时状态与最近 20 条诊断事件 |
| `data/LocaleHelper.kt` | 应用内语言切换（`system` / `zh-rCN` / `en` / `ru`） |
| `net/UpdateCheck.kt` | 后台随机间隔检查最新版本与匿名 ping（内部吞异常，无固定周期流量） |
| `tools/diag.sh` | 一键 `adb` 真机诊断脚本（进程、系统 `uimode`、`SenseDarkService` dump、logcat） |

## 2. 系统组件与特权边界

- **Manifest 组件**：
  - `ui.MainActivity`（`MAIN`/`LAUNCHER` + `QS_TILE_PREFERENCES`）
  - `service.SenseDarkService`（`exported="false"`，`foregroundServiceType="specialUse"`）
  - `service.SenseDarkTileService`（`BIND_QUICK_SETTINGS_TILE`）
  - `service.BootReceiver`（`RECEIVE_BOOT_COMPLETED`）
  - `rikka.shizuku.ShizukuProvider`（`${applicationId}.shizuku`）
- **运行时监听**：
  - `BroadcastReceiver`：`ACTION_SCREEN_OFF`、`ACTION_SCREEN_ON`、`ACTION_USER_PRESENT`、`ACTION_CONFIGURATION_CHANGED`、`ACTION_POWER_SAVE_MODE_CHANGED`
  - `ContentObserver`：`Settings.Secure.getUriFor("ui_night_mode")`（检测系统定时深色开启/外部手动切换）
- **特权命令边界**：
  - 优先执行 `cmd uimode night yes|no`（Shizuku UserService 或 Root `su`）；不支持该命令的设备自动降级为 `settings put secure ui_night_mode 2|1`。
  - 系统数据只读（`UiModeManager` / `Settings.Secure` / `PowerManager`），仅通过上述特权命令切换主题与申请 Doze 白名单。

## 3. 数据存储与参数契约

- **持久化**：Jetpack DataStore Preferences（`PrefsRepository`），默认值与范围与 iOS 端（`../ios/SDCommon.h`）保持一致：`upLux=130`（1–300）、`downLux=20`（0–50）、`switchDelaySec=2`（0–15）、`samplingIntervalSec=3`（1–15）、`powerSaveSamplingIntervalSec=30`（10–60）、`pauseOnManual=true`。
- **运行态**：内存单例 `RuntimeState`（`StateFlow<SenseDarkSnapshot>`），由 `SenseDarkService` 写入，`MainViewModel` 和 `SenseDarkTileService` 订阅。

## 4. 构建、测试与真机诊断

在 `android/` 目录执行（需 JDK 17+ 与 Android SDK 36）：

```bash
# 运行核心决策引擎单元测试
./gradlew testDebugUnitTest

# 构建 Debug / Release APK
./gradlew assembleDebug
./gradlew assembleRelease

# 一键 adb 真机诊断（输出进程状态、系统 uimode、SenseDarkService 内部快照与 logcat）
bash tools/diag.sh
```

也可直接用单条 `adb` 命令拉取服务快照：

```bash
adb shell dumpsys activity service com.starmoor.sensedark/.service.SenseDarkService
```

## 5. 硬红线与暗坑

1. **长截屏兼容壳**：`SenseDarkScreen` 必须用原生 `ScrollView` 包裹 `ComposeView`，否则 Android 9 / MIUI 11 等旧 ROM 的长截屏服务识别不到可滚动视图。
2. **与系统定时深色协作**：检测到系统定时深色（`MODE_NIGHT_AUTO` / `MODE_NIGHT_CUSTOM`）被重新开启时必须自动礼让并停传感器，防止与系统调度反复拉锯；点击「重新接管」再恢复。
3. **双端参数对齐**：调整阈值默认值或取值范围时，必须同步 `../ios/SDCommon.h` 与 `SenseDarkPrefs.kt`。
4. **签名与发版隔离**：Release 签名参数仅通过 `~/.gradle/gradle.properties` 或环境变量 `SENSEDARK_KEYSTORE_*` 注入，严禁把 keystore 或口令提交入库。
