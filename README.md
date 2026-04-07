# SenseDark for Android

Automatically switches the Android Light/Dark theme based on the ambient light sensor. Works with **Shizuku** (no root) or **Root** (Magisk / KernelSU / APatch).

中文说明见[下方](#中文说明)。

## How it works

- Reads the light sensor via `SensorManager` and switches themes with `cmd uimode night yes|no`, falling back to `settings put secure ui_night_mode` where `cmd uimode` is missing.
- Two thresholds (defaults: light ≥ 130 lux, dark ≤ 20 lux) and a hold delay (default: 2 s) avoid flicker near the boundary or from brief shadows.
- Stops sampling when the screen is off and resumes on unlock; manual theme changes pause automation until the next unlock.
- Takes over from the system dark mode schedule when enabled, and yields back if the system schedule is re-enabled.
- Includes Battery Saver policies (keep normal, slow down sampling, or pause), a Quick Settings tile (tap to toggle, long-press for settings), start on boot, optional foreground-service keep-alive (off by default, no notification), and in-app language switching (Follow System / 简体中文 / English / Русский).

## Compatibility

Requires Android 9+ (`minSdk 28`) and either Shizuku or Root (Auto mode uses Shizuku when available, then Root). Tested on a Xiaomi MI 6 running Android 9 with Magisk, where `cmd uimode night` works natively.

## Build

Requires JDK 17+ and Android SDK 36.

```bash
./gradlew assembleDebug     # debug build
./gradlew assembleRelease   # unsigned; configure signingConfig before distributing a release APK
```

Design notes: [ANDROID-DESIGN.md](ANDROID-DESIGN.md). The iOS jailbreak counterpart is at [starmoor/SenseDark](https://github.com/starmoor/SenseDark); the two share only the product concept and default thresholds.

---

## 中文说明

**光感深色（Android 版）**，根据环境光传感器（lux）自动切换系统浅色/深色主题。支持 **Shizuku（免 Root）** 或 **Root（Magisk / KernelSU / APatch）**。

- 通过 `SensorManager` 读取光线传感器，使用 `cmd uimode night yes|no` 切换主题，不支持该命令的设备回退至 `settings put secure ui_night_mode`。
- 双阈值滞回（默认浅色 ≥ 130 lux、深色 ≤ 20 lux）加切换延迟（默认 2 秒）防临界抖动或短暂遮挡误触。
- 灭屏停采样，解锁恢复；手动切换主题后暂停自动，下次解锁恢复；开启时接管系统定时深色，若运行中检测到系统定时被重新开启则自动让位并停止传感器。
- 支持系统省电策略（保持不变 / 降频采样 / 暂停切换）、下拉快捷磁贴（短按启停、长按进设置）、开机自启、可选前台服务保活（默认关闭无常驻通知，开启后发静默通知提高进程优先级），以及应用内语言切换（跟随系统 / 简体中文 / English / Русский）。
- 要求 Android 9+（`minSdk 28`），已在小米 6（Android 9 / Magisk）实测；构建需 JDK 17+ 与 Android SDK 36，执行 `./gradlew assembleDebug` 或 `./gradlew assembleRelease`（Release 未配置签名，需自行补充 `signingConfig`）。

---

## Screenshots / 示例截图

<p><img src="docs/screenshot-1.jpg" width="300" alt="SenseDark main controls: live lux readout, current mode badge, thresholds, delay, and sampling interval"> <img src="docs/screenshot-2.jpg" width="300" alt="Start on boot, battery saver policy, Shizuku/Root permission mode, foreground keep-alive, and diagnostics"></p>

## Support

Questions, bug reports and feature requests: [starmoordev@gmail.com](mailto:starmoordev@gmail.com)

## 支持

问题反馈、Bug 报告与功能建议：[starmoordev@gmail.com](mailto:starmoordev@gmail.com)
