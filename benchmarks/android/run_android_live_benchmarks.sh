#!/usr/bin/env bash
set -euo pipefail

PKG="com.ranjan.somiq"
ACT=".MainActivity"
ITERATIONS="${1:-5}"

if ! adb get-state >/dev/null 2>&1; then
  echo "No Android device/emulator connected via adb." >&2
  exit 1
fi

echo "=== Somiq Android Live Benchmark (pkg=${PKG}, iterations=${ITERATIONS}) ==="

echo ""
echo "--- 1. Cold Startup (am start -S -W) ---"
cold_total=0
for i in $(seq 1 "$ITERATIONS"); do
  adb shell am force-stop "$PKG"
  sleep 1
  out=$(adb shell am start -S -W "${PKG}/${ACT}" | tr -d '\r')
  total_ms=$(echo "$out" | awk -F': ' '/TotalTime/ {print $2}' | tail -n 1)
  wait_ms=$(echo "$out" | awk -F': ' '/WaitTime/ {print $2}' | tail -n 1)
  echo "  Iteration $i: TotalTime=${total_ms}ms WaitTime=${wait_ms}ms"
  cold_total=$((cold_total + total_ms))
done
echo "  Avg Cold TotalTime: $((cold_total / ITERATIONS))ms"

echo ""
echo "--- 2. Warm/Hot Foreground Resume (am start -W) ---"
hot_total=0
for i in $(seq 1 "$ITERATIONS"); do
  adb shell input keyevent KEYCODE_HOME
  sleep 1
  out=$(adb shell am start -W "${PKG}/${ACT}" | tr -d '\r')
  total_ms=$(echo "$out" | awk -F': ' '/TotalTime/ {print $2}' | tail -n 1)
  echo "  Iteration $i: Hot/Warm TotalTime=${total_ms}ms"
  hot_total=$((hot_total + total_ms))
done
echo "  Avg Hot/Warm TotalTime: $((hot_total / ITERATIONS))ms"

echo ""
echo "--- 3. Frame Timing & Jank (dumpsys gfxinfo during scroll gestures) ---"
adb shell dumpsys gfxinfo "$PKG" reset >/dev/null
for _ in 1 2 3; do
  adb shell input swipe 500 1600 500 500 250
  adb shell input swipe 500 500 500 1600 250
done
adb shell dumpsys gfxinfo "$PKG" | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" || true

echo ""
echo "--- 4. Memory Footprint (dumpsys meminfo) ---"
adb shell dumpsys meminfo "$PKG" | grep -E "TOTAL PSS|TOTAL RSS|Native Heap|Dalvik Heap" | head -n 6 || true
