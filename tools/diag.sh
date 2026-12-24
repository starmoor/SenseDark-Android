#!/usr/bin/env bash
# SenseDark (Android) 一键 adb 真机诊断脚本
# 用法：在 android/ 目录下执行 bash tools/diag.sh [adb-serial]

set -euo pipefail

ADB=(adb)
if [ $# -ge 1 ]; then
    ADB=(adb -s "$1")
fi

PKG="com.starmoor.sensedark"
SVC="${PKG}/.service.SenseDarkService"

echo "=== 1. 设备与进程状态 ==="
"${ADB[@]}" get-state
PID="$("${ADB[@]}" shell pidof "$PKG" 2>/dev/null | tr -d '\r' || true)"
echo "App PID: ${PID:-NOT_RUNNING}"

echo ""
echo "=== 2. 系统当前深浅色状态 (cmd uimode night / ui_night_mode) ==="
"${ADB[@]}" shell cmd uimode night 2>/dev/null | tr -d '\r' || true
echo -n "settings secure ui_night_mode: "
"${ADB[@]}" shell settings get secure ui_night_mode 2>/dev/null | tr -d '\r' || true

echo ""
echo "=== 3. SenseDarkService 内部状态快照 (dumpsys) ==="
"${ADB[@]}" shell dumpsys activity service "$SVC" 2>/dev/null | tr -d '\r' | sed -n '/=== SenseDark Android Service Dump ===/,$p'

echo ""
echo "=== 4. 最近 Logcat 摘要 ==="
"${ADB[@]}" logcat -d -t 40 -s SenseDark:* AndroidRuntime:E 2>/dev/null | tr -d '\r' || true
