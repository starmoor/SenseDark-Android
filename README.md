# SenseDark for Android (root)

Switches the system Light/Dark theme automatically based on the ambient light sensor. Requires root (Magisk / KernelSU / APatch).

The app samples the light sensor through `SensorManager`, applies hysteresis with two thresholds plus a hold time, and flips the theme via a root shell running `cmd uimode night yes|no`, falling back to `settings put secure ui_night_mode` where the command is missing. Screen-off pauses sampling, a manual theme change pauses automation until the next unlock, and a quick-settings tile toggles the whole thing.

中文说明：**光感深色（Android Root 版）**，环境光自动切换系统深浅色。lux ≥ 浅色阈值切浅色，≤ 深色阈值切深色，两阈值间的滞回区防抖动；手动切换后暂停自动，下次解锁恢复；灭屏停采样。需要 Root 权限（Magisk / KernelSU / APatch 通用）。

常驻内存实测（MI 6 / Android 9 / Magisk，`dumpsys meminfo`）：纯常驻态（开机自启或磁贴拉起服务、从未打开 UI）约 26–27MB PSS，其中私有脏页约 20MB；libsu 另有一个常驻 `su` 子进程约 1.7MB RSS。打开过一次 UI 后进程不会自动缩回去，Activity 已销毁时仍实测稳定在约 107MB PSS：其中约 27MB 是 APK 文件映射（clean，内存压力下系统直接回收），约 30MB 是 MIUI 挂在进程上的 EGL/GL 图形缓冲，其余是 Compose 堆；这些缓冲何时释放未深究。

## Build

```bash
./gradlew assembleRelease   # release APK 未配签名，需自行接 signingConfig；调试直接 assembleDebug
```

Requires JDK 17+. minSdk 28 — verified on a Xiaomi MI 6 running Android 9 with Magisk, where `cmd uimode night` works natively.

## Memory footprint

Measured on the MI 6 (Android 9, Magisk) with `dumpsys meminfo`:

The resident state is one foreground-service process. Started from boot or the quick-settings tile with the UI never opened, it settles at 26–27 MB PSS, of which about 20 MB is private dirty (roughly 6 MB ART/Java heap, 2.3 MB native heap, 11.5 MB "unknown" and 5 MB apk/dex mappings make up the rest). libsu additionally keeps one warm `su` child process while the service runs, at 1.7 MB RSS.

Once the UI has been opened the process does not shrink back on its own. With the activity already destroyed it still sat at a stable ~107 MB PSS on this device: about 27 MB is the APK file mapping (clean, the system drops it under memory pressure), about 30 MB is graphics buffers (EGL/GL mtrack) that MIUI keeps attached to the process, and the rest is the Compose heap. When exactly MIUI lets go of those buffers was not investigated.

The full technical spec (architecture, API contracts, platform pitfalls, construction checklist) is in [ANDROID-DESIGN.md](ANDROID-DESIGN.md). The iOS jailbreak counterpart is a separate repo (`sensedark/ios`); the two share the product idea and default thresholds, nothing else.

---

## Screenshot / 示例截图

<p><img src="docs/screenshot-1.jpg" width="300" alt="The SenseDark app: live lux readout, current-mode badge, threshold and delay sliders"> <img src="docs/screenshot-2.jpg" width="300" alt="Permission mode with root granted, background behaviour and the diagnostics section"></p>
