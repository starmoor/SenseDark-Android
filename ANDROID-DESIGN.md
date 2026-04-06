# SenseDark（光感深色）Android Root 版技术设计文档

> **文档目标**：作为后续实施模型（含轻量/低成本代码模型）的**交钥匙工程规格书**。所有关键架构决策、API 版本锁死、Android 平台暗坑、核心状态机契约、单测用例及分步施工清单均在此明确，实施阶段只需按图索骥，禁止自行更改核心契约。

---

## 一、可行性评估与产品形态选型

### 1.1 技术可行性结论：**完全可行，且比 iOS 越狱版更稳健**

与 iOS 越狱版需要逆向私有框架（`IOHIDEventSystemClient`、`UISUserInterfaceStyleMode`、`DBSDeviceAppearanceScheduleController`）不同，Android Root App 的核心链路全部建立在公开或长期稳定的系统接口上：

| 核心能力 | Android 实现方案 | 跨版本 / 跨 ROM 稳定性 |
| --- | --- | --- |
| 读取环境光（lux） | 标准 `SensorManager` (`Sensor.TYPE_LIGHT`)，在前台服务中运行 | 极高。屏蔽高通/联发科 ADSP 与 Sensor HAL 碎片化，无需读 `sysfs` |
| 切换系统深浅色 | Root 常驻 shell（`libsu`）执行 `cmd uimode night yes\|no`（异常时降级 `settings put secure ui_night_mode 2\|1`） | 高。Android 10–16 原生命令，兼容 AOSP/Pixel、HyperOS/MIUI、OneUI、ColorOS、OriginOS |
| 灭屏停采样 / 解锁恢复 | 动态注册 `ACTION_SCREEN_OFF`、`ACTION_SCREEN_ON`、`ACTION_USER_PRESENT` | 极高。系统级标准广播 |
| 监测用户手动切换 | `ContentObserver("ui_night_mode")` + 动态 `ACTION_CONFIGURATION_CHANGED` 双路监听 + 单调时钟去重窗 | 高。覆盖快捷开关、系统设置、第三方触发 |
| 开机自启 + 后台保活 | `BOOT_COMPLETED` 启动 `specialUse` 前台服务（Android 15/16 明确放行）+ Root 自动配置 Doze 白名单与 `appops` | 高。彻底解决普通 Android App 被杀后台痛点 |

### 1.2 为什么选择「独立 Root App（APK）」而非 Magisk 纯模块 / LSPosed 模块

| 维度 | **独立 Root App（选定）** | LSPosed 模块 | Magisk / KSU 模块 + WebUI |
| --- | --- | --- | --- |
| 安装门槛 | 仅需 Root（Magisk / KernelSU / APatch 通用），**装完即用不重启** | 必须额安装 Zygisk + LSPosed，勾选作用域并重启 | 需在管理器刷入 ZIP 并重启 |
| 传感器兼容 | 原生 `SensorManager`，全机型零适配 | 需 Hook `system_server`，跨 ROM 易变更 | 原生 C/Rust daemon 难统一跨厂商读取 Sensor HAL |
| UI 与交互 | Material 3 单页应用 + 下拉快捷磁贴（QS Tile） | 仍需独立配置 App | 依赖 KSU/APatch/MMRL WebUI |
| 通知栏代价 | 前台服务通知设为 `IMPORTANCE_MIN`（静默、无状态栏图标、下拉折叠） | 无通知 | 无通知 |

**结论**：独立 Root App 在**用户友好度、跨 ROM 稳定性、开发维护成本**上全面胜出，且可通过 `IMPORTANCE_MIN` 静默通知 + QS 快捷磁贴做到近乎系统原生的使用体验。

### 1.3 与 iOS 版功能对齐矩阵

| 功能点 | iOS 版 (`Tweak.x` / `SDCommon.h`) | Android Root 版 |
| --- | --- | --- |
| 唯一标识 / 包名 | `com.starmoor.sensedark` | `com.starmoor.sensedark` |
| 浅色阈值 `upLux` | 默认 `25`，范围 `1..100` | 默认 `25`，范围 `1..100`（完全对齐） |
| 深色阈值 `downLux` | 默认 `10`，范围 `0..100`（保证 `< upLux`） | 默认 `10`，范围 `0..100`（保证 `< upLux`） |
| 切换延迟 `switchDelay` | 默认 `2` 秒，范围 `0..15` | 默认 `2` 秒，范围 `0..15` |
| 采样间隔 `interval` | 默认 `3` 秒，范围 `1..15` | 默认 `3` 秒，范围 `1..15` |
| 手动切换后暂停 | 默认开，下次解锁恢复 | 默认开，下次解锁恢复 |
| 实时环境光读数 | 读取 SpringBoard 同一采样流 | 订阅 Service 同一传感器流（单源） |
| 灭屏停采样 | 监听 `displayStatus`，解锁恢复 | 监听 `SCREEN_OFF`，解锁/无锁屏亮屏恢复 |
| 开机自启 | 随 SpringBoard 启动 | `BOOT_COMPLETED` 自动拉起（可开关，默认开） |
| 快捷控制 | 原生显示与亮度选项页 | App 主页 + 下拉快捷设置磁贴（短按启停 / 长按直达配置页） |
| 与系统定时互斥 | 原生选项页三选一互斥 | **双向互斥**：开启时提示接管系统定时；运行中检测到用户重开系统定时则自动让位并停传感器 |
| 多语言 | 中文 / 英文 / 俄文 | 简体中文 / 英文 / 俄文（完全复用文案） |

---

## 二、目录结构与构建规范（版本锁死）

### 2.1 仓库布局

在当前 `sensedark` 仓库下新增独立子目录 `android/`。iOS 侧源码已整体迁入 `ios/`（2026-11-19 重构，`git mv` 保留历史；CI workflow 用 `working-directory: ios` 适配）。

```text
sensedark/
├── ANDROID-DESIGN.md            # 本设计文档
├── artwork/icon.svg             # 共享图标源文件
├── dist-repo/site/android/      # 后续 Android 发布目录
├── ios/                         # iOS tweak 源码（Makefile/Tweak.x/头文件等）
└── android/                     # 新增：完整 Android Gradle 工程
    ├── build.gradle.kts
    ├── settings.gradle.kts
    ├── gradle.properties
    ├── gradlew / gradlew.bat
    ├── gradle/
    │   ├── libs.versions.toml   # 唯一依赖版本源
    │   └── wrapper/gradle-wrapper.properties
    └── app/
        ├── build.gradle.kts
        ├── proguard-rules.pro
        └── src/
            ├── main/
            │   ├── AndroidManifest.xml
            │   ├── java/com/starmoor/sensedark/
            │   │   ├── SenseDarkApp.kt
            │   │   ├── data/
            │   │   │   ├── SenseDarkPrefs.kt
            │   │   │   ├── PrefsRepository.kt
            │   │   │   └── RuntimeState.kt
            │   │   ├── engine/
            │   │   │   └── AmbientDecisionEngine.kt
            │   │   ├── root/
            │   │   │   └── RootSystemController.kt
            │   │   ├── service/
            │   │   │   ├── LightSensorMonitor.kt
            │   │   │   ├── SenseDarkService.kt
            │   │   │   ├── BootReceiver.kt
            │   │   │   └── SenseDarkTileService.kt
            │   │   └── ui/
            │   │       ├── MainActivity.kt
            │   │       ├── MainViewModel.kt
            │   │       ├── SenseDarkScreen.kt
            │   │       └── theme/Theme.kt
            │   └── res/
            │       ├── drawable/          # Adaptive Icon 前景/背景 + 单色通知/磁贴图标
            │       ├── mipmap-anydpi-v26/ # ic_launcher.xml / ic_launcher_round.xml
            │       ├── values/strings.xml         # 英文（默认）
            │       ├── values-zh-rCN/strings.xml  # 简体中文
            │       └── values-ru/strings.xml      # 俄语
            └── test/java/com/starmoor/sensedark/engine/
                └── AmbientDecisionEngineTest.kt   # 核心状态机 JVM 单元测试
```

### 2.2 构建工具链与依赖版本锁死（已验证匹配本机环境）

> **本机已核实环境**：OpenJDK 21、Android SDK 位于 `~/Library/Android/sdk`，已安装 `platforms/android-36` 与 `build-tools/36.0.0`（注意：本机**未安装** `android-35`，故 `compileSdk` 必须为 `36`）。

在 `android/gradle/wrapper/gradle-wrapper.properties` 中使用：
- `distributionUrl=https\://services.gradle.org/distributions/gradle-9.7.1-bin.zip`

在 `android/gradle/libs.versions.toml` 中锁死以下版本：

```toml
[versions]
agp = "9.5.1"
kotlin = "2.4.21"
composeBom = "2025.05.00"
coreKtx = "1.16.0"
lifecycle = "2.9.0"
activityCompose = "1.10.1"
datastore = "1.1.7"
coroutines = "1.10.2"
libsu = "6.0.0"
junit = "4.13.2"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycle" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-material-icons-extended = { group = "androidx.compose.material", name = "material-icons-extended" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
kotlinx-coroutines-android = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines" }
libsu-core = { group = "com.github.topjohnwu.libsu", name = "core", version.ref = "libsu" }
junit = { group = "junit", name = "junit", version.ref = "junit" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

SDK 与编译选项（`android/app/build.gradle.kts`）：
- `namespace = "com.starmoor.sensedark"`
- `applicationId = "com.starmoor.sensedark"`
- `minSdk = 29`（Android 10，原生系统级深色模式与 `cmd uimode night` 起始版本）
- `compileSdk = 36`
- `targetSdk = 36`
- `JavaVersion.VERSION_17`（JDK 21 下编译目标用 17 最稳，兼容 AGP/Kotlin）
- `settings.gradle.kts` 的 `dependencyResolutionManagement.repositories` 必须包含：`google()`, `mavenCentral()`, `maven("https://jitpack.io")`（`libsu` 托管在 JitPack）。
- **无多余重量级框架**：不引入 Hilt/Dagger/Room/Navigation-Compose，单页应用 + 轻量单例容器即可，降低编译复杂度与便宜模型出错率。

### 2.3 `AndroidManifest.xml` 完整契约

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <!-- 声明环境光传感器为非强制（允许无传感器模拟器安装，运行时提示不支持） -->
    <uses-feature android:name="android.hardware.sensor.light" android:required="false" />

    <application
        android:name=".SenseDarkApp"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.DayNight.NoActionBar">

        <activity
            android:name=".ui.MainActivity"
            android:exported="true"
            android:launchMode="singleTop">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <!-- 长按快捷设置磁贴（QS Tile）直达配置页，弱化独立 App 存在感 -->
            <intent-filter>
                <action android:name="android.service.quicksettings.action.QS_TILE_PREFERENCES" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>

        <service
            android:name=".service.SenseDarkService"
            android:exported="false"
            android:foregroundServiceType="specialUse">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Continuous ambient light sensor monitoring for automatic system dark mode switching on rooted devices" />
        </service>

        <receiver
            android:name=".service.BootReceiver"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
            </intent-filter>
        </receiver>

        <service
            android:name=".service.SenseDarkTileService"
            android:exported="true"
            android:icon="@drawable/ic_sensedark_mono"
            android:label="@string/app_name"
            android:permission="android.permission.BIND_QUICK_SETTINGS_TILE">
            <intent-filter>
                <action android:name="android.service.quicksettings.action.QS_TILE" />
            </intent-filter>
        </service>

    </application>
</manifest>
```

> **红线提醒**：`BootReceiver` **禁止**声明 `ACTION_LOCKED_BOOT_COMPLETED`（设备未解锁前 Credential-Encrypted Storage 不可用，读 DataStore 会直接崩溃）。

---

## 三、总体架构与数据流

单进程、单向数据流架构：Activity、ForegroundService、QS Tile、BootReceiver 全部运行在同一进程内，通过 `PrefsRepository`（持久化）与 `RuntimeState`（内存 `StateFlow`）零 IPC 同步，彻底避免跨进程竞态。

```mermaid
flowchart TD
    UI["MainActivity / SenseDarkScreen (Compose)"]
    TILE["SenseDarkTileService (QS Tile)"]
    PREFS["PrefsRepository (DataStore Preferences)"]
    STATE["RuntimeState (In-Process StateFlow Singleton)"]
    SVC["SenseDarkService (ForegroundService specialUse)"]
    SENSOR["LightSensorMonitor (Sensor.TYPE_LIGHT)"]
    SYS["System Receivers & ContentObserver\n(SCREEN_OFF/ON, USER_PRESENT, ui_night_mode, CONFIG_CHANGED)"]
    ENGINE["AmbientDecisionEngine\n(Pure Kotlin State Machine)"]
    ROOT["RootSystemController\n(libsu Persistent Root Shell)"]

    UI -->|"修改配置 / 启停开关"| PREFS
    UI -->|"启停 Service / 申请 Root"| SVC
    TILE -->|"一键启停"| PREFS
    TILE -->|"启停 Service"| SVC

    PREFS -->|"Flow<SenseDarkPrefs>"| SVC
    PREFS -->|"Flow<SenseDarkPrefs>"| UI
    STATE -->|"liveLux, running, paused, dark, logs"| UI
    STATE -->|"running, paused"| TILE

    SENSOR -->|"onLuxSample(lux)"| ENGINE
    SYS -->|"onScreenOff / onUnlocked / onSystemDarkChanged"| ENGINE
    PREFS -->|"onPrefsUpdated(prefs)"| ENGINE

    ENGINE -->|"SwitchDarkMode(targetDark)"| ROOT
    ENGINE -->|"StartSensor / StopSensor"| SENSOR
    ENGINE -->|"更新运行态快照"| STATE
    ROOT -->|"cmd uimode night yes/no"| OS["Android UiModeManagerService"]
    OS -.->|"触发配置/设置变更"| SYS
```

---

## 四、核心状态机设计（`AmbientDecisionEngine`）

这是整个项目的灵魂模块。**必须写成纯 Kotlin 类，不依赖任何 `android.*` 类**（时钟、调度器、执行回调全部通过构造函数注入），以便在 JVM 上用 `kotlinx-coroutines-test` 做 100% 确定性单元测试。

### 4.1 数据模型定义

```kotlin
// data/SenseDarkPrefs.kt
data class SenseDarkPrefs(
    val enabled: Boolean = false,           // 首次安装默认关，授权 Root 后用户手动开启
    val upLux: Int = 130,                   // >= upLux 切浅色，范围 1..300
    val downLux: Int = 20,                   // <= downLux 切深色，范围 0..50
    val switchDelaySec: Int = 2,            // 越限防抖秒数，范围 0..15（0=立即）
    val samplingIntervalSec: Int = 3,       // 采样/评估间隔秒数，范围 1..15
    val pauseOnManual: Boolean = true,      // 手动切换深浅色后暂停自动，解锁恢复
    val startOnBoot: Boolean = true         // 开机自动启动服务
) {
    /** 统一钳制，防止异常配置或 downLux >= upLux 导致滞回失效 */
    fun sanitized(): SenseDarkPrefs {
        val safeUp = upLux.coerceIn(1, 100)
        val rawDown = downLux.coerceIn(0, 100)
        val safeDown = if (rawDown >= safeUp) (safeUp - 2).coerceAtLeast(0) else rawDown
        return copy(
            upLux = safeUp,
            downLux = safeDown,
            switchDelaySec = switchDelaySec.coerceIn(0, 15),
            samplingIntervalSec = samplingIntervalSec.coerceIn(1, 15)
        )
    }
}
```

```kotlin
// data/RuntimeState.kt
enum class RootStatus { UNKNOWN, GRANTED, DENIED }

data class DiagnosticEvent(
    val timestampMs: Long,
    val message: String
)

data class SenseDarkSnapshot(
    val serviceRunning: Boolean = false,
    val sensorActive: Boolean = false,
    val sensorAvailable: Boolean = true,
    val liveLux: Float? = null,             // null = 尚未采集到
    val isDarkNow: Boolean = false,
    val pausedByManual: Boolean = false,
    val yieldedToSystemSchedule: Boolean = false, // true = 检测到系统定时深色开启，优雅让位
    val systemScheduleActive: Boolean = false,    // 当前系统是否开启了自带定时深色（AUTO / CUSTOM）
    val screenOff: Boolean = false,
    val pendingTargetDark: Boolean? = null, // 非空表示正在防抖倒计时中
    val rootStatus: RootStatus = RootStatus.UNKNOWN,
    val backgroundOptimized: Boolean = false,
    val lastError: String? = null,
    val recentLogs: List<DiagnosticEvent> = emptyList() // 最多保留 20 条
)
```

### 4.2 必须规避的三大 Android 专属算法陷阱

#### 陷阱 A：`Sensor.TYPE_LIGHT` 是 `ON_CHANGE` 传感器，不能照搬 iOS 回调驱动防抖
- **iOS 行为**：`IOHIDEventSystemClient` 按 `ReportInterval` 周期性持续推送 lux，哪怕光线不变。
- **Android 行为**：`Sensor.TYPE_LIGHT` 仅在光照值变化时触发 `onSensorChanged`。如果光线从 `30 lux` 降到 `5 lux` 后保持不变，**只会收到一次回调**。
- **正确实现（两级协程定时器）**：
  1. **Trailing-edge 采样节流（应对 `samplingIntervalSec`）**：
     - 每次 `onRawLux(lux: Float)` 到达：
       - 立即更新 `latestLux = lux` 并对外发布 `liveLux`（UI 实时响应）。
       - 计算距上次 `evaluate(lux)` 的耗时 `elapsed = nowMs - lastEvaluateAtMs`。
       - 若 `elapsed >= intervalMs`（或从未评估过）：取消待定节流任务，立即执行 `evaluate(lux)` 并更新 `lastEvaluateAtMs = nowMs`。
       - 若 `elapsed < intervalMs`：若当前没有待定节流任务（`throttleJob?.isActive != true`），则启动 `throttleJob = scope.launch { delay(intervalMs - elapsed); evaluate(latestLux) }`。
     - **效果**：光线剧烈抖动时最多每 `interval` 秒评估一次（省电且稳定）；光线突然跌破阈值并静止时，最晚在剩余窗口结束后必定用最新值评估一次，**绝不漏切**。
  2. **主动倒计时防抖（应对 `switchDelaySec`）**：
     - 在 `evaluate(lux)` 中：
       - 计算期望切换方向 `wantDark: Boolean?`：
         - `lux >= prefs.upLux && isDarkNow` -> `wantDark = false`（切浅色）
         - `lux <= prefs.downLux && !isDarkNow` -> `wantDark = true`（切深色）
         - 其他情况（在滞回区 `(downLux, upLux)` 或已经处于目标外观）-> `wantDark = null`
       - 若 `wantDark == null`：取消 `debounceJob`，`pendingTargetDark = null`，返回。
       - 若 `wantDark == pendingTargetDark && debounceJob?.isActive == true`：保持原倒计时不变，返回。
       - 若 `prefs.switchDelaySec == 0`：取消旧 `debounceJob`，立即发起 `triggerSwitch(wantDark, lux)`。
       - 否则：取消旧 `debounceJob`，设置 `pendingTargetDark = wantDark`，启动：
         ```kotlin
         debounceJob = scope.launch {
             delay(prefs.switchDelaySec * 1000L)
             pendingTargetDark = null
             // 二次核验状态，防止倒计时期间状态已变化
             if (canAutoSwitch() && isDarkNow != wantDark) {
                 triggerSwitch(wantDark, latestLux ?: lux)
             }
         }
         ```

#### 陷阱 B：Android 切换深色是跨进程异步的，必须用「单调时钟 + 目标值去重窗」区分自身切换 vs 手动切换
- 不能用同步布尔变量 `isSwitching = true; execCmd(); isSwitching = false;`！因为 `cmd uimode` 进程返回后，Android 系统广播 `ACTION_CONFIGURATION_CHANGED` / `ContentObserver` 通常滞后 50–800ms 才送达本进程。
- **正确实现**：
  ```kotlin
  private data class SelfSwitchWindow(val targetDark: Boolean, val expiresAtMs: Long)
  private var selfSwitchWindow: SelfSwitchWindow? = null
  private val SELF_SWITCH_WINDOW_MS = 2000L
  ```
  - 发起 `triggerSwitch(targetDark)` **之前**：先写入 `selfSwitchWindow = SelfSwitchWindow(targetDark, clockMs() + SELF_SWITCH_WINDOW_MS)`，再异步调用 `switchExecutor(targetDark)`。
  - 若 `switchExecutor` 返回 `false`（Root 失败/命令失败）：立即清 `selfSwitchWindow = null`，记录错误日志。
  - 当系统通知 `onSystemDarkChanged(newIsDark: Boolean)` 到达：
    1. 若 `newIsDark == isDarkNow`：无实际变化，忽略（防双路监听 `ContentObserver` + `ACTION_CONFIGURATION_CHANGED` 重复触发！）。
    2. 更新 `isDarkNow = newIsDark`，同时取消不合时宜的 `debounceJob`（若 `pendingTargetDark == newIsDark`）。
    3. 检查去重窗：
       - 若 `selfSwitchWindow != null && clockMs() <= selfSwitchWindow.expiresAtMs && selfSwitchWindow.targetDark == newIsDark`：
         - 命中**自身切换回声**！清 `selfSwitchWindow = null`，不暂停自动切换。
       - 否则：
         - 判定为**外部/用户手动切换**！
         - 若 `prefs.enabled && prefs.pauseOnManual && !pausedByManual && !yieldedToSystemSchedule && !screenOff`：
           - 设置 `pausedByManual = true`，取消 `debounceJob` 和 `throttleJob`，记录日志 `"Manual switch detected -> paused until unlock"`。

#### 陷阱 C：与系统原生定时深色模式的双向互斥让位（消除双控制面认知冲突）
Android 系统设置中自带「日落到日出 (`MODE_NIGHT_AUTO = 0`)」与「自定义时段 (`MODE_NIGHT_CUSTOM = 3`，API 30+)」。为避免 SenseDark 与系统定时互相覆盖打架，在行为层复刻 iOS 的「严格单调度器互斥」：
- **系统定时判定函数**（无权限即可调用 `UiModeManager.nightMode`）：
  ```kotlin
  fun isSystemScheduleActive(uiModeManager: UiModeManager): Boolean {
      val mode = uiModeManager.nightMode
      return mode == UiModeManager.MODE_NIGHT_AUTO ||
          (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mode == UiModeManager.MODE_NIGHT_CUSTOM)
  }
  ```
- **方向 1（开启 / 重新接管 -> 零闪烁退出系统定时）**：
  - 用户在 App 启用总开关（确认接管）或点击「重新接管」/ QS 磁贴接管时，若当前 `systemScheduleActive == true`：
  - 先发起一次**同态接管命令**：以**当前实际外观 `isDarkNow`** 为目标调用 `triggerSwitch(isDarkNow)`（即 `cmd uimode night yes` 或 `no`），把系统的 `nightMode` 从 `AUTO/CUSTOM` 退出到确定的 `YES/NO`，**视觉零闪烁**且自动进入 `SelfSwitchWindow` 去重窗不会误判为手动切换。
  - 同时置 `yieldedToSystemSchedule = false`、`pausedByManual = false`、`systemScheduleActive = false`，调用 `reconcileSensor()` 恢复监测。
- **方向 2（运行中检测到用户重开系统定时 -> 优雅让位，解锁不抢回）**：
  - 当 `ContentObserver("ui_night_mode")` 回调触发且检测到 `isSystemScheduleActive == true`（且不在接管保护窗内）时，调用 `engine.onSystemScheduleDetected(active = true)`：
    - 置 `systemScheduleActive = true`；
    - 若当前 `prefs.enabled` 为 `true`：置 `yieldedToSystemSchedule = true`，取消所有 `debounceJob` / `throttleJob`，调用 `reconcileSensor()` **立即停止传感器（零耗电）**，记录日志 `"System schedule enabled -> yielded control"`。
  - **关键语义区别**：
    - `pausedByManual`（在快捷开关临时翻转外观）-> **下次解锁自动恢复**。
    - `yieldedToSystemSchedule`（用户特地进系统设置开了系统定时）-> **解锁时绝不自动抢回！** 仅当用户主动点击「重新接管」或重开开关/磁贴时才恢复接管。

### 4.3 传感器生命周期唯一不变式与状态转换表

对齐 iOS 版 `ReconcileSensor()` 哲学——所有状态变更后统一调用 `reconcileSensor()` 收敛传感器启停，禁止散落手动开关：

```kotlin
// 唯一不变式：
// 启用 且 亮屏 且 未让位给系统定时 -> 传感器在线（即使 pausedByManual=true，
// 仍保持读数供 UI 展示，只是 evaluate 不触发切换；灭屏、关闭或让位给系统定时必停！）
val shouldRunSensor = prefs.enabled && !screenOff && !yieldedToSystemSchedule
```

| 外部事件 | 状态变更 | 对传感器 / 定时器的动作 |
| --- | --- | --- |
| `onPrefsUpdated(newPrefs)` | 更新 `prefs = newPrefs.sanitized()`；若 `enabled` 从 `false -> true` 则清 `pausedByManual = false` 与 `yieldedToSystemSchedule = false` | 取消 `debounceJob`；调用 `reconcileSensor()`；若 `samplingIntervalSec` 变更且传感器在跑则重启传感器 |
| `onScreenOff()` | `screenOff = true` | 取消 `debounceJob` & `throttleJob`；调用 `reconcileSensor()`（立即停传感器） |
| `onUnlocked()`（`USER_PRESENT` 或无锁屏 `SCREEN_ON`） | `screenOff = false`；`pausedByManual = false`（**保留 `yieldedToSystemSchedule` 不变**） | 清 `lastEvaluateAtMs = 0`（解锁后首帧立即评估）；调用 `reconcileSensor()`（若未让位则恢复传感器） |
| `onManualResume()`（用户在 App 点击「立即恢复」） | `pausedByManual = false` | 清 `lastEvaluateAtMs = 0`；若已有 `latestLux` 则立即 `evaluate(latestLux)` |
| `onSystemScheduleDetected(active)` | 更新 `systemScheduleActive = active`；若 `active && prefs.enabled` 则设 `yieldedToSystemSchedule = true` | 取消 `debounceJob` & `throttleJob`；调用 `reconcileSensor()`（立即停传感器） |
| `onRetakeFromSystemSchedule()`（点击「重新接管」/ 磁贴接管） | `yieldedToSystemSchedule = false`；`pausedByManual = false`；`systemScheduleActive = false` | 若系统仍处定时态则发同态 `triggerSwitch(isDarkNow)` 退出系统定时；清 `lastEvaluateAtMs = 0`；调用 `reconcileSensor()` |
| `onSystemDarkChanged(newIsDark)` | 见 4.2 陷阱 B 去重逻辑 | 若判定手动切换则设 `pausedByManual = true` 并取消 `debounceJob` |

### 4.4 强制 JVM 单元测试用例清单（`AmbientDecisionEngineTest.kt`）

实施模型**必须编写并全部跑通**以下 12 个单元测试（使用 `runTest` + `advanceTimeBy` + 注入的 `testScheduler::currentTime`）：

1. `switchToDarkAfterDelay`: 初始浅色，`up=25, down=10, delay=2s`，单次输入 `lux=5` 后不再输入新样本 -> `t=1.9s` 未切换，`t=2.0s` 准确触发 `switch(true)`。（**验证修复 `ON_CHANGE` 陷阱**）
2. `switchToLightAfterDelay`: 初始深色，输入 `lux=30` -> `t=2.0s` 触发 `switch(false)`。
3. `hysteresisZoneNoSwitch`: `down=10, up=25`，浅色下输入 `15` 不切，深色下输入 `15` 不切。
4. `briefShadowCancelsDebounce`: 浅色下 `t=0` 输入 `lux=5`，`t=1.0s` 恢复 `lux=20`（回到滞回区）-> `t=5.0s` 绝不触发切换。
5. `instantSwitchWhenDelayZero`: `delay=0`，越限时立即切换无需等待。
6. `trailingEdgeThrottlePreservesLastSample`: `interval=3s, delay=0`，`t=0` 输入 `lux=20`（不切），`t=0.5s` 输入 `lux=5`（越限且后续静止）-> `t=3.0s` 自动评估 `lux=5` 并触发切深色。
7. `selfSwitchEchoDoesNotPause`: 引擎自己触发 `switch(true)`，300ms 后收到 `onSystemDarkChanged(true)` -> `pausedByManual` 仍为 `false`。
8. `manualSwitchPausesUntilUnlock`: 无自身切换窗时收到 `onSystemDarkChanged(true)` -> `pausedByManual == true`，后续 `lux=50` 不再切换；调用 `onUnlocked()` 后 `pausedByManual == false`，新采样 `lux=50` 恢复自动切浅色。
9. `screenOffStopsSensorAndCancelsPending`: 正在防抖倒计时中收到 `onScreenOff()` -> 传感器停止且倒计时取消，时间推进后不触发切换。
10. `prefsSanitizationPreventsInvertedThresholds`: 配置 `upLux=10, downLux=15` -> 自动修正为 `downLux=8`，保持滞回区。
11. `systemScheduleDetectedYieldsAndStopsSensor`: 运行中调用 `onSystemScheduleDetected(true)` -> `yieldedToSystemSchedule == true`、传感器立即停止、挂起防抖被取消；随后调用 `onUnlocked()` **仍保持让位且不重启传感器**。
12. `retakeControlFromSystemScheduleResumesSensor`: 让位态调用 `onRetakeFromSystemSchedule()` -> `yieldedToSystemSchedule == false`、发送同态接管命令退出系统定时（不触发手动暂停）、传感器重新启动并恢复自动切换。

---

## 五、系统集成层设计

### 5.1 Root 控制器（`root/RootSystemController.kt`）

- **初始化**（在 `SenseDarkApp.onCreate()` 的 `companion object init` 中，严格遵循 `libsu 6.0.0` 规范）：
  ```kotlin
  Shell.enableVerboseLogging = BuildConfig.DEBUG
  Shell.setDefaultBuilder(
      Shell.Builder.create()
          .setFlags(Shell.FLAG_REDIRECT_STDERR)
          .setTimeout(10)
  )
  ```
- **所有 Shell 调用必须在 `Dispatchers.IO` 执行，严禁阻塞主线程**。
- 提供 4 个核心挂起方法：
  1. `suspend fun checkAndRequestRoot(): Boolean`
     - 调用 `Shell.getShell()` 并检查 `shell.isRoot`（异步触发 Magisk/KSU/APatch 授权弹窗）。
  2. `suspend fun setDarkMode(dark: Boolean): Result<Unit>`
     - 主命令：`cmd uimode night yes`（dark=true）或 `cmd uimode night no`（dark=false）。
     - 若主命令 `isSuccess` 为 `false`，回退执行：`settings put secure ui_night_mode 2`（dark=true）或 `1`（dark=false）。
     - 若均失败则返回 `Result.failure(...)` 并附 stderr 信息。
  3. `suspend fun optimizeBackgroundPolicy(packageName: String): Boolean`
     - 依次执行（单次批处理命令，减少开销）：
       ```bash
       dumpsys deviceidle whitelist +com.starmoor.sensedark
       appops set com.starmoor.sensedark RUN_IN_BACKGROUND allow
       appops set com.starmoor.sensedark RUN_ANY_IN_BACKGROUND allow
       ```
  4. `suspend fun isInDozeWhitelist(packageName: String): Boolean`
     - 直接通过 Android 公开 API `PowerManager.isIgnoringBatteryOptimizations(packageName)` 查询，甚至不需要消耗一次 root shell！

### 5.2 传感器封装（`service/LightSensorMonitor.kt`）

- 获取 `sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)`。
- 若返回 `null`：更新 `RuntimeState` 中 `sensorAvailable = false`，不崩溃。
- `start(intervalSec: Int, onLux: (Float) -> Unit)`：
  - 幂等保护：若已注册且 `intervalSec` 未变直接返回；若 `intervalSec` 变化则先 `unregisterListener` 再重新注册。
  - 注册参数：`samplingPeriodUs = intervalSec * 1_000_000`，`maxReportLatencyUs = 0`（禁用硬件 FIFO 批处理延迟，确保即时响应）。
  - 回调在专用 `HandlerThread("SenseDarkSensor")` 接收后转发给协程，避免主线程压力。
- `stop()`：安全调用 `unregisterListener`，置位 `running = false`。

### 5.3 前台服务（`service/SenseDarkService.kt`）

1. **前台通知设计（静默无打扰）**：
   - Channel ID：`sensedark_service`
   - 重要度：`NotificationManager.IMPORTANCE_MIN`（状态栏不显示图标、无声音、无震动、折叠在通知栏底部）
   - 标题：`SenseDark` / `光感深色`
   - 动态副标题（随状态更新，且做了内容变化去重，避免频繁 `notify()` 耗电）：
     - 运行中：`运行中 · 浅色 / 深色`（不把每秒跳动的 lux 刷进通知栏，省电！）
     - 手动暂停：`已暂停（手动切换），解锁后恢复`
     - 让位给系统定时：`已让位给系统定时深色`
   - 点击通知跳回 `MainActivity`。
   - 启动时使用 `ServiceCompat.startForeground(this, NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)`（API 34+ 必传 `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`，API 29–33 传 `0`）。
2. **启动与停止**：
   - `onStartCommand` 返回 `START_STICKY`。
   - 提供静态工具方法 `SenseDarkService.start(context)`（内部调用 `ContextCompat.startForegroundService`）、`SenseDarkService.stop(context)`、`SenseDarkService.retakeControl(context)`（发 `ACTION_RETAKE_CONTROL` 触发 `engine.onRetakeFromSystemSchedule()`）与 `SenseDarkService.resumeManual(context)`（触发 `engine.onManualResume()`）。
   - **关键保护**：若用户未开启 `enabled` 时被系统 `START_STICKY` 重建，读取 DataStore 发现 `enabled == false` 应立即 `stopSelf()`。
3. **系统事件监听（在 `onCreate` 注册，`onDestroy` 注销）**：
   - **屏幕与解锁广播**（使用 `ContextCompat.registerReceiver(..., ContextCompat.RECEIVER_NOT_EXPORTED)`）：
     - `Intent.ACTION_SCREEN_OFF` -> `engine.onScreenOff()`
     - `Intent.ACTION_USER_PRESENT` -> `engine.onUnlocked()`
     - `Intent.ACTION_SCREEN_ON` -> 检查 `!(getSystemService(KeyguardManager::class.java)?.isKeyguardLocked ?: false)`，若当前无锁屏则直接调用 `engine.onUnlocked()`！
     - `Intent.ACTION_CONFIGURATION_CHANGED` -> 读取 `isSystemDark(applicationContext)` 并回调 `engine.onSystemDarkChanged(isDark)`
   - **深色设置监听**（双保险 + 系统定时冲突检测）：
     - `contentResolver.registerContentObserver(Settings.Secure.getUriFor("ui_night_mode"), false, observer)`
     - 回调里做两件事：
       1. 先读 `isSystemScheduleActive(uiModeManager)`：若变为 `true` 则立即调用 `engine.onSystemScheduleDetected(true)`（优雅让位，停传感器）；若变为 `false` 则调用 `engine.onSystemScheduleDetected(false)` 同步状态位。
       2. 再以 `isSystemDark(applicationContext)` 作为真源回调 `engine.onSystemDarkChanged(isDark)`（不直接猜 `ui_night_mode` 枚举，因为 `0=auto` 时实际深浅色仍以 `Configuration.UI_MODE_NIGHT_MASK` 为准）！
   - 同时覆写 `Service.onConfigurationChanged(newConfig: Configuration)`，提取 `(newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES` 通知引擎。
   - 初始状态校准：`onCreate` 时立即通过 `PowerManager.isInteractive` 和 `KeyguardManager.isKeyguardLocked` 同步初始 `screenOff`，通过 `isSystemDark(applicationContext)` 同步初始 `isDarkNow`，通过 `isSystemScheduleActive(uiModeManager)` 同步初始 `systemScheduleActive`。

### 5.4 开机自启（`service/BootReceiver.kt`）

- 仅处理 `Intent.ACTION_BOOT_COMPLETED`。
- 使用 `goAsync()` + 后台协程读取 `PrefsRepository.prefsFlow.first()`：
  - 仅当 `prefs.enabled && prefs.startOnBoot` 时调用 `SenseDarkService.start(context)`。
  - 最后务必在 `finally` 中调用 `pendingResult.finish()`。
- 说明：Android 15/16 允许从 `BOOT_COMPLETED` 启动 `specialUse` 类型前台服务。为防止极少数国产 ROM 抛 `ForegroundServiceStartNotAllowedException`，外部包 `try-catch (e: Exception)` 并记录日志不崩溃。

### 5.5 快捷设置磁贴（`service/SenseDarkTileService.kt`）

- **长按磁贴直达配置页**：由 `AndroidManifest.xml` 中 `MainActivity` 声明的 `ACTION_QS_TILE_PREFERENCES` 原生接管，无需额外代码。
- `onStartListening()`：订阅一次 `PrefsRepository` + `RuntimeState` 刷新 Tile 状态：
  - `enabled == false` -> `Tile.STATE_INACTIVE`，副标题 `已关闭`
  - `enabled == true && yieldedToSystemSchedule` -> `Tile.STATE_INACTIVE`，副标题 `已让位`
  - `enabled == true && pausedByManual` -> `Tile.STATE_ACTIVE`，副标题 `已暂停`
  - `enabled == true && !pausedByManual && !yieldedToSystemSchedule` -> `Tile.STATE_ACTIVE`，副标题 `运行中`
- `onClick()`：
  - 若 `enabled == true && yieldedToSystemSchedule`：调用 `SenseDarkService.retakeControl(this)`（一键重新接管并关闭系统定时）。
  - 否则直接切换 `enabled` 开关（开启时若系统处于定时态同样自动接管）；并在 `Service` 状态变化时调用 `TileService.requestListeningState(...)` 主动刷新磁贴。

---

## 六、UI 与交互设计（Material 3 / Jetpack Compose）

单页极简设计，不搞多级页面，零学习成本。完全适配系统深浅色切换（使用 `dynamicDarkColorScheme` / `dynamicLightColorScheme` 在 Android 12+ 跟随 Material You，Android 10–11 回退深蓝主题色对齐 `icon.svg` 的 `#131A3D`）。

### 6.1 页面从上到下布局蓝图

1. **TopAppBar**：标题 `光感深色`（英文 `SenseDark` / 俄文 `SenseDark`）；右侧放一个低调图标按钮（如 `Icons.Outlined.SettingsBrightness`）一键跳转系统「显示设置」（`Intent(Settings.ACTION_DISPLAY_SETTINGS)`），方便查看或对比系统深色设置。
2. **主状态与实时光照卡片（Hero Card）**：
   - 第一行：左侧状态徽章（圆点 + 文本：`由光感深色接管` / `已让位给系统定时` / `已暂停（手动切换）` / `已关闭` / `无环境光传感器`）+ 右侧大号主开关 `Switch`。
   - **开启前冲突确认弹窗**：用户点击主开关开启时，若 `systemScheduleActive == true`，弹出简洁 `AlertDialog`：「检测到系统已开启定时深色模式，启用光感深色后将关闭系统定时并由环境光接管。」（取消 / 接管并开启），确认后执行零闪烁接管。
   - 若处于 `yieldedToSystemSchedule`：卡片内高亮提示「检测到系统定时深色已开启，已自动让位」并显示「重新接管」按钮（点击调用 `SenseDarkService.retakeControl`）。
   - 若处于 `pausedByManual`：显示小按钮「立即恢复」（点击调用 `SenseDarkService.resumeManual`）。
   - 第二行：大号数字实时读数 `42 lux`（未采样时显示 `-- lux`），右侧显示当前系统外观芯片（`浅色` / `深色`）以及防抖进行中提示（如 `即将切深色…`）。
   - 第三行：**可视化滞回标尺条**（极小自定义 `Canvas` 或 `Box` 进度条，宽 0–100 lux）：
     - `[0, downLux]` 深色区间
     - `(downLux, upLux)` 滞回缓冲区间（灰蓝半透明）
     - `[upLux, 100]` 浅色区间
     - 当前 `liveLux` 的竖线指示器（`coerceIn(0f, 100f)`）
     - *价值*：让用户一眼看懂两个阈值和滞回缓冲的关系，调试阈值极爽！
3. **Root 与后台保活卡片（权限状态区）**：
   - 状态 1（`RootStatus.DENIED` 或 `UNKNOWN`）：醒目错误/提示色卡片，说明「需要 Root 权限（Magisk / KernelSU / APatch）以切换系统深色模式」，附按钮「授予 Root 权限」。
   - 状态 2（`RootStatus.GRANTED` 且 `!backgroundOptimized`）：提示「建议一键加入后台白名单以防被系统清理」，附按钮「一键优化后台」（点一下用 Root 跑 `deviceidle whitelist` + `appops`）。
   - 状态 3（全部就绪）：收起为紧凑的一行状态条「✓ Root 已授权 · 后台已优化」。
   - Android 13+ 首次开启总开关时，可选温和引导通知权限（即使用户拒绝 `POST_NOTIFICATIONS`，服务依然可以启动，不硬性阻断）。
4. **参数配置分组卡片（完全对齐 iOS 版）**：
   - **浅色阈值（lux）**：滑块 `1..100`（步进 1，显示当前整数值）+ 说明文字。拖动时若 `upLux <= downLux + 1`，可自动微调 `downLux` 或在底部红字提醒，保证滞回有效。
   - **深色阈值（lux）**：滑块 `0..100`（步进 1，显示当前整数值）+ 说明文字。
   - **切换延迟（秒）**：滑块 `0..15`（步进 1，0 显示「立即」）+ 说明文字。
   - **传感器采样间隔（秒）**：滑块 `1..15`（步进 1）+ 说明文字。
   - **手动切换后暂停自动**：开关 + 说明文字。
   - **开机自动启动**：开关 + 说明文字。
5. **可折叠诊断与测试卡片（默认折叠）**：
   - 两个测试按钮：「测试切浅色」「测试切深色」（直接测 Root 命令是否在该 ROM 生效，排障神器！注意测试按钮调用时需带自身切换标记或明确说明）。
   - 最近 20 条运行日志（等宽字体，带时间戳，如 `16:30:12 lux=6 -> dark`）。

### 6.2 图标资产规范

直接复用 `artwork/icon.svg` 的图形设计（深蓝渐变底 `#131A3D -> #05060D` + 居中白色左半填充圆环）：
- `res/drawable/ic_launcher_background.xml`：`<gradient>` `#131A3D` 到 `#05060D`（45° 对角线性渐变）。
- `res/drawable/ic_launcher_foreground.xml`：在 `108dp × 108dp` Adaptive Icon 安全区（中心 `66dp` 圆内）绘制与 `icon.svg` 等比例的白色左半填充圆。
- `res/drawable/ic_sensedark_mono.xml`：`24dp × 24dp` 纯白单色矢量图标，用于通知栏小图标与 QS 快捷磁贴。

### 6.3 三语文案对照表（对齐 `SDAmbientPanel.h`）

| Key | `values` (English) | `values-zh-rCN` (简体中文) | `values-ru` (Русский) |
| --- | --- | --- | --- |
| `app_name` | `SenseDark` | `光感深色` | `SenseDark` |
| `current_lux` | `Current Ambient Light` | `当前环境光` | `Текущая освещенность` |
| `light_threshold_title` | `Light Threshold (lux)` | `浅色阈值（lux）` | `Порог светлого (лк)` |
| `light_threshold_desc` | `Switches to Light appearance when ambient light reaches or exceeds this level. Should be higher than the Dark threshold to prevent flickering.` | `环境光达到或高于此亮度时切换为浅色外观。应高于深色阈值，两者之间的差值为防闪烁缓冲。` | `Переключает на светлое оформление, когда освещенность достигает или превышает это значение. Должно быть выше порога темного, чтобы избежать мерцания.` |
| `dark_threshold_title` | `Dark Threshold (lux)` | `深色阈值（lux）` | `Порог темного (лк)` |
| `dark_threshold_desc` | `Switches to Dark appearance when ambient light falls to or below this level. Lower values require darker environments (dark room ~0–10, indoor lighting ~15–50).` | `环境光低于或等于此亮度时切换为深色外观。数值越小越暗才切换（暗室约 0–10，室内灯光约 15–50）。` | `Переключает на темное оформление, когда освещенность падает до этого значения или ниже. Чем меньше значение, тем темнее должно быть (темная комната ~0–10, в помещении ~15–50).` |
| `switch_delay_title` | `Switch Delay (sec)` | `切换延迟（秒）` | `Задержка переключения (сек)` |
| `switch_delay_desc` | `Ambient light must stay past the threshold for this duration before switching, preventing accidental triggers from brief shadows (0 = instant).` | `光线越过阈值后需持续保持该秒数才执行切换，防止短暂遮挡传感器误触发（0 秒为立即切换）。` | `Освещенность должна оставаться за порогом в течение этого времени перед переключением, чтобы избежать ложных срабатываний (0 = мгновенно).` |
| `sampling_interval_title` | `Sampling Interval (sec)` | `传感器采样间隔（秒）` | `Интервал опроса датчика (сек)` |
| `sampling_interval_desc` | `How often the ambient light sensor is polled. Shorter intervals respond faster; longer intervals save battery.` | `环境光传感器的检测周期。数值越小响应越快，数值越大越省电。` | `Частота опроса датчика освещенности. Меньший интервал ускоряет отклик, больший экономит заряд.` |
| `pause_manual_title` | `Pause After Manual Switch` | `手动切换后暂停自动` | `Пауза после ручной смены` |
| `pause_manual_desc` | `Pauses automatic ambient switching when you manually change appearance in Quick Settings or Settings, resuming after the next unlock.` | `在快捷开关或设置中手动切换深浅色后，暂时停止环境光自动切换，下次锁屏解锁后自动恢复。` | `Приостанавливает автоматическую смену при ручном переключении в быстрых настройках или Настройках и возобновляет после разблокировки.` |
| `start_on_boot_title` | `Start on Boot` | `开机自动启动` | `Запуск при загрузке` |
| `start_on_boot_desc` | `Automatically resume ambient light monitoring after the device restarts.` | `设备重启并解锁后自动恢复环境光监测服务。` | `Автоматически запускать мониторинг освещенности после перезагрузки устройства.` |
| `status_yielded_schedule` | `Yielded to System Schedule` | `已让位给系统定时` | `Уступлено системному расписанию` |
| `action_retake_control` | `Take Over Again` | `重新接管` | `Вернуть управление` |
| `dialog_schedule_conflict_title` | `System Dark Mode Schedule Active` | `检测到系统定时深色` | `Активно системное расписание` |
| `dialog_schedule_conflict_body` | `Your system currently uses a scheduled dark mode. Enabling SenseDark will turn off the system schedule and take over automatic switching.` | `系统当前已开启定时深色模式。启用光感深色将关闭系统定时，改为由环境光接管自动切换。` | `В системе включена смена темы по расписанию. Включение SenseDark отключит системное расписание и передаст управление датчику освещенности.` |

---

## 七、CI 构建与发布流对接

1. **GitHub Actions（`.github/workflows/android-release.yml`）**：
   - 运行环境：`ubuntu-latest` + `actions/setup-java@v4`（Temurin 17/21）+ `gradle/actions/setup-gradle@v4`。
   - 每次 push 到 `android/**` 或 `workflow_dispatch`：执行 `./gradlew testDebugUnitTest assembleDebug` 验证单测与编译。
   - 推送 `android-v*` 或 `v*` 标签时：构建 Release APK（若仓库配置了 `ANDROID_KEYSTORE_BASE64` 等 Secrets 则正式签名，否则产出可调试签名/自签名 APK 并明确标注），附到 GitHub Release。
2. **`dist-repo/` 网站更新**：
   - 后续发布时更新 `dist-repo/site/index.html` 的 Android 卡片，指向 GitHub Releases APK 下载页（或 `/android/` 下的最新版本 302 跳转）。

---

## 八、分阶段施工清单（给实施模型的执行步骤）

> **致实施模型**：严格按以下 5 个 Phase 顺序推进，**每个 Phase 末尾必须跑完对应的验证命令并全部通过，再进入下一个 Phase**。不要一次性生成全部文件后才第一次编译。

### Phase 1：工程骨架与编译打通
1. 创建 `android/` 下 Gradle 工程骨架：`settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`app/proguard-rules.pro`、`gradle/wrapper/`（可用 Gradle wrapper jar 或先下载标准 Gradle 8.11.1 生成 wrapper）。
2. 创建 `AndroidManifest.xml`、图标矢量资源、三语 `strings.xml` 和最小可运行的 `SenseDarkApp.kt` + 占位 `MainActivity.kt`。
3. **验证命令**：
   ```bash
   cd android && ./gradlew assembleDebug
   ```
   必须退出码 0 并产出 `app/build/outputs/apk/debug/app-debug.apk`。

### Phase 2：数据层 + 核心状态机 + 12 项 JVM 单元测试
1. 实现 `data/SenseDarkPrefs.kt`、`data/PrefsRepository.kt`、`data/RuntimeState.kt`。
2. 实现纯 Kotlin 的 `engine/AmbientDecisionEngine.kt`（严格落实第四节的 Trailing-edge 节流、主动协程防抖、2000ms 去重窗、双向系统定时让位与接管、唯一 `reconcileSensor()` 不变式）。
3. 编写 `app/src/test/java/com/starmoor/sensedark/engine/AmbientDecisionEngineTest.kt`，覆盖 4.4 节全部 12 个测试用例。
4. **验证命令**：
   ```bash
   cd android && ./gradlew testDebugUnitTest
   ```
   必须 12/12 全部 PASS。

### Phase 3：Root 控制层 + 传感器 + 前台服务 + 广播 + QS 磁贴
1. 实现 `root/RootSystemController.kt`（`libsu 6.0.0` 常驻 shell、`cmd uimode night` + `settings` 降级、Doze/AppOps 优化）。
2. 实现 `service/LightSensorMonitor.kt`（`HandlerThread` + `maxReportLatencyUs = 0`）。
3. 实现 `service/SenseDarkService.kt`（`specialUse` 静默通知、`RECEIVER_NOT_EXPORTED` 系统广播、无锁屏 `ACTION_SCREEN_ON` 兼容、`ContentObserver("ui_night_mode")` + `onConfigurationChanged` 双路监听）。
4. 实现 `service/BootReceiver.kt`（仅 `BOOT_COMPLETED`）与 `service/SenseDarkTileService.kt`。
5. **验证命令**：
   ```bash
   cd android && ./gradlew testDebugUnitTest assembleDebug
   ```

### Phase 4：Material 3 Compose 完整 UI
1. 实现 `ui/theme/Theme.kt`（Material You 动态色 + 深蓝回退色）。
2. 实现 `ui/MainViewModel.kt`（串联 `PrefsRepository`、`RuntimeState`、`RootSystemController`、`SenseDarkService` 启停）。
3. 实现 `ui/SenseDarkScreen.kt`（Hero 状态卡 + 可视化滞回标尺条 + Root/后台保活状态卡 + 6 项配置控件 + 可折叠诊断与测试面板）和 `ui/MainActivity.kt`（`enableEdgeToEdge()`）。
4. **验证命令**：
   ```bash
   cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
   确认零编译错误、零严重 Lint 报错。

### Phase 5：实机验收清单（ADB + Root 真机）
安装 `adb install -r android/app/build/outputs/apk/debug/app-debug.apk` 后按序核验：
1. **Root 授权**：首次打开点击授权，Magisk/KSU/APatch 弹出授权框，通过后显示「Root 已授权」。
2. **基础切换**：展开诊断面板点「测试切深色」「测试切浅色」，系统立即切换无报错。
3. **自动滞回与防抖**：打开总开关，用手遮挡光线传感器 -> UI `liveLux` 降至 `<= 10`，等待 2 秒后系统自动切深色；移开手电筒照亮 -> 升至 `>= 25`，等待 2 秒后自动切浅色；短遮 0.5 秒移开 -> 不误切。
4. **手动暂停与解锁恢复**：下拉快捷开关手动切一次外观 -> App 显示「已暂停（手动切换）」，再遮传感器不切；锁屏再解锁 -> 状态恢复「运行中」，自动切换恢复。
5. **灭屏停采样**：灭屏后查看 `adb shell dumpsys sensorservice`，确认 `com.starmoor.sensedark` 不再持有 `TYPE_LIGHT` 监听；亮屏解锁后恢复。
6. **开机自启与 QS 磁贴**：添加快捷设置磁贴，验证短按启停、**长按磁贴直达配置页**；重启手机解锁后确认服务自动拉起。
7. **系统定时双向互斥**：
   - 在系统设置开启「定时深色（日落到日出/自定义）」后打开 SenseDark 总开关 -> 弹出接管确认框，确认后零闪烁退出系统定时并由光感接管；
   - SenseDark 运行中进入系统设置重新开启「定时深色」-> SenseDark 自动变为「已让位给系统定时」且 `dumpsys sensorservice` 确认传感器已停止；锁屏再解锁仍保持让位不抢回；点击「重新接管」或短按磁贴后恢复接管。

---

## 九、实施模型红线清单（绝对禁止踩的坑）

1. **禁止照搬 iOS 回调驱动防抖**：Android `TYPE_LIGHT` 是 `ON_CHANGE`，必须用协程 `delay` 主动计时，不能等下一次传感器事件来检查时间差。
2. **禁止在主线程执行 `libsu` `Shell.cmd(...).exec()`**：必须切 `Dispatchers.IO`。
3. **禁止用同步 boolean 区分自身切换与手动切换**：跨进程回声有 50–800ms 延迟，必须使用单调时钟 + 目标值去重窗（2000ms）。
4. **禁止在 `BootReceiver` 中注册 `LOCKED_BOOT_COMPLETED`**：Direct Boot 阶段访问 DataStore 会崩溃。
5. **禁止不带 Flag 调用 `registerReceiver`**：`targetSdk = 36` 下必须用 `ContextCompat.registerReceiver(..., ContextCompat.RECEIVER_NOT_EXPORTED)`。
6. **禁止用 `UiModeManager.nightMode` 直接判断当前是深还是浅**：系统处于 `MODE_NIGHT_AUTO` / `MODE_NIGHT_CUSTOM` 时它不是 YES/NO；一律以 `Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES` 为唯一真源（`UiModeManager.nightMode` 仅用于判定系统定时是否开启）。
7. **禁止在 `yieldedToSystemSchedule == true` 时于解锁事件自动抢回控制权**：让位态必须停传感器且跨解锁保持，仅响应用户主动「重新接管」或重开开关/磁贴。
8. **禁止修改仓库根目录的 iOS 代码或 `Makefile`**。
9. **禁止省略 `AmbientDecisionEngineTest` 的 12 个单元测试**。
