# SenseDark for Android (root)

Switches the system Light/Dark theme automatically based on the ambient light sensor. Requires root (Magisk / KernelSU / APatch).

The app samples the light sensor through `SensorManager`, applies hysteresis with two thresholds plus a hold time, and flips the theme via a root shell running `cmd uimode night yes|no`, falling back to `settings put secure ui_night_mode` where the command is missing. Screen-off pauses sampling, a manual theme change pauses automation until the next unlock, and a quick-settings tile toggles the whole thing.

中文说明：**光感深色（Android Root 版）**，环境光自动切换系统深浅色。lux ≥ 浅色阈值切浅色，≤ 深色阈值切深色，两阈值间的滞回区防抖动；手动切换后暂停自动，下次解锁恢复；灭屏停采样。需要 Root 权限（Magisk / KernelSU / APatch 通用）。

## Build

```bash
./gradlew assembleRelease   # release APK 未配签名，需自行接 signingConfig；调试直接 assembleDebug
```

Requires JDK 17+. minSdk 28 — verified on a Xiaomi MI 6 running Android 9 with Magisk, where `cmd uimode night` works natively.

The full technical spec (architecture, API contracts, platform pitfalls, construction checklist) is in [ANDROID-DESIGN.md](ANDROID-DESIGN.md). The iOS jailbreak counterpart is a separate repo (`sensedark/ios`); the two share the product idea and default thresholds, nothing else.
