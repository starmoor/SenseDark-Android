# SenseDark for Android（光感深色 Android 版）

[简体中文](#简体中文) | [English](#english)

---

<a id="简体中文"></a>

## 简体中文

**SenseDark for Android（光感深色 Android 版）** 是一款根据环境光传感器（lux）自动切换系统浅色/深色主题的 Android 工具应用，支持 **Shizuku（免 Root）** 或 **Root（Magisk / KernelSU / APatch）**。

下载 APK 请前往 [Releases](https://github.com/starmoor/SenseDark-Android/releases/latest)，直接安装即可。

### 特性

- **双阈值滞回与防抖**：默认浅色阈值 ≥ `130 lux`、深色阈值 ≤ `20 lux`，配合切换延迟（默认 `2 s`），防止临界亮度抖动或短暂遮挡误触发。
- **灭屏停采样 & 手动暂停**：灭屏时自动停止光线采样、解锁恢复；检测到用户手动切换主题后暂停自动接管，直到下次解锁恢复。
- **与系统定时深色智能协作**：开启自动光感时接管系统定时深色模式；若运行期间检测到系统定时深色被用户重新开启，则自动让位并停止传感器。
- **完善的系统集成与保活**：
  - 支持系统省电模式策略（保持不变 / 降频采样 / 暂停切换）；
  - 提供下拉快捷设置磁贴（短按启停、长按进入设置页）；
  - 支持开机自启与可选前台服务保活（默认关闭无常驻通知，开启后发送静默通知以提升进程优先级）；
  - 支持应用内语言切换（跟随系统 / 简体中文 / English / Русский）。

### 工作原理

- 通过 Android `SensorManager` 读取环境光传感器实时照度（lux）。
- 权限支持 **自动模式（优先 Shizuku，不可用时回退 Root）**，调用 `cmd uimode night yes|no` 切换系统深浅色；在缺少 `cmd uimode` 的设备上自动回退至 `settings put secure ui_night_mode`。

### 兼容性

- 系统要求：**Android 9+（`minSdk 28`）**，需授予 Shizuku 或 Root 权限。
- 实测设备：小米 6（Android 9 / Magisk），原生支持 `cmd uimode night`。

---

<a id="english"></a>

## English

**SenseDark for Android** automatically switches the Android Light/Dark theme based on the ambient light sensor (lux). It works with either **Shizuku** (no root) or **Root** (Magisk / KernelSU / APatch).

Download the APK from [Releases](https://github.com/starmoor/SenseDark-Android/releases/latest) and install it directly.

### Features

- **Dual-Threshold Hysteresis & Debounce**: Defaults of light ≥ `130 lux`, dark ≤ `20 lux`, and a `2 s` hold delay prevent flickering near boundaries or from brief shadows.
- **Screen-Off & Manual Pause**: Stops sampling when the screen turns off and resumes on unlock; manual theme changes pause automation until the next unlock.
- **System Schedule Coexistence**: Takes over from the system dark mode schedule when enabled, and automatically yields back (stopping the sensor) if the system schedule is re-enabled.
- **System Integration & Keep-Alive**:
  - Configurable Battery Saver policy (keep normal, slow down sampling, or pause);
  - Quick Settings tile (tap to toggle, long-press to open settings);
  - Start on boot and optional foreground-service keep-alive (off by default with no persistent notification; posts a silent notification when enabled);
  - In-app language switcher (Follow System / 简体中文 / English / Русский).

### How It Works

- Reads the ambient light sensor via Android `SensorManager`.
- Supports **Auto permission mode** (uses Shizuku when available, falling back to Root) and switches themes with `cmd uimode night yes|no`, falling back to `settings put secure ui_night_mode` where `cmd uimode` is unavailable.

### Compatibility

- Requires **Android 9+ (`minSdk 28`)** with either Shizuku or Root access.
- Tested on a Xiaomi MI 6 running Android 9 with Magisk, where `cmd uimode night` works natively.

---

## 构建 / Build

Requires **JDK 17+** & **Android SDK 36**:

```bash
./gradlew assembleDebug     # debug build
./gradlew assembleRelease   # signed when SENSEDARK_KEYSTORE_* properties are set, otherwise unsigned
```

Release signing reads `SENSEDARK_KEYSTORE_PATH` / `SENSEDARK_KEYSTORE_PASSWORD` / `SENSEDARK_KEY_ALIAS` / `SENSEDARK_KEY_PASSWORD` from `~/.gradle/gradle.properties` or the environment. The keystore itself is never part of the repo.

## 示例截图 / Screenshots

<p><img src="docs/screenshot-1.jpg" width="300" alt="SenseDark main controls: live lux readout, current mode badge, thresholds, delay, and sampling interval"> <img src="docs/screenshot-2.jpg" width="300" alt="Start on boot, battery saver policy, Shizuku/Root permission mode, foreground keep-alive, and diagnostics"></p>

## 相关与反馈 / Links & Support

- Design doc: [ANDROID-DESIGN.md](ANDROID-DESIGN.md)
- iOS counterpart: [starmoor/SenseDark](https://github.com/starmoor/SenseDark)
- Support: [starmoordev@gmail.com](mailto:starmoordev@gmail.com)
