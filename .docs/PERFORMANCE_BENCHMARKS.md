# Somiq — Cross-Platform Performance Benchmarks

This document defines the performance benchmark suites and latency/frame/memory budgets for **Somiq** across **Android**, **Desktop (JVM)**, and **iOS**.

Reference methodology for Android: [*Benchmark Your Android App: 12 Tests Every Developer Should Run*](https://medium.com/@prakash_ranjan/benchmark-your-android-app-12-tests-every-developer-should-run-ca95862789ee).

---

## 1. Benchmark Matrix (Android, Desktop JVM & iOS)

| # | Benchmark | Android (`SomiqMacrobenchmarkTests.kt` + `adb` live) | Desktop / JVM (`ChatPerformanceBenchmarkTest.kt`) | iOS (`SomiqPerformanceTests.swift`) | Target Budget |
|---|-----------|--------------------------------------------------------|--------------------------------------------------|-------------------------------------|---------------|
| 1 | **Cold Startup** | `coldStartup` (`StartupMode.COLD`) / `am start -S -W` | Room DB + Koin cold init (`dbInit`) | `testColdLaunchPerformance` (`XCTApplicationLaunchMetric`) | Android < 1500 ms; DB init < 500 ms |
| 2 | **Warm & Hot Startup** | `warmAndHotStartup` (`StartupMode.WARM`) / `am start -W` | Re-observing active Flow snapshots | `testLaunchMemoryAndCpuFootprint` | < 600 ms |
| 3 | **Scrolling Performance** | `scrollingPerformance` (`FrameTimingMetric`) / `gfxinfo` | N/A (UI frame pacing tested on Android/iOS) | `testChatScrollPerformance` (`scrollDecelerationMetric`) | p95 frame < 16.6 ms (60 fps), jank < 5% |
| 4 | **Navigation Performance** | `navigationPerformance` (`ChatList -> NewChat -> Back`) | N/A (screen transition inflation) | `XCUIApplication` screen transitions | p95 frame < 16.6 ms |
| 5 | **Search UI Responsiveness** | `searchUiResponsiveness` (typing query & list render) | Debounce + state transition latency | `XCTClockMetric` typing -> results | < 100 ms UI reaction |
| 6 | **Search Filtering Execution Time** | `searchFilteringExecution` (`FrameTimingMetric`) | `searchCachedParticipants(2000 rows)` p95 | `XCTClockMetric` local filter | p95 < 150 ms |
| 7 | **Database Query Performance** | `databaseQueryPerformance` (Room cold load) | `bulkInsert`, `observeConversations`, `observeMessages(2000)` | Covered via shared KMP Room SQLite | p95 < 250 ms (convs), < 400 ms (2k msgs) |
| 8 | **Image Loading & Scrolling** | `imageLoadingAndScrolling` (`FrameTimingMetric` + `MemoryUsageMetric`) | Coil 3 memory/disk cache (`25%` RAM / `200 MB` disk) | `scrollDecelerationMetric` + `XCTMemoryMetric` | Smooth fling, bounded heap |
| 9 | **Animation Performance** | `animationPerformance` (message scroll, banners, reaction pill) | Compose Skiko desktop frame loop | `XCTOSSignpostMetric` | p95 frame < 16.6 ms |
| 10 | **Memory Usage** | `memoryUsage` (`MemoryUsageMetric.Mode.Max`) / `dumpsys meminfo` | `heapDelta` across 5,000 WS frames + Room ops | `XCTMemoryMetric` | No unbounded leak across flows |
| 11 | **Pagination** | `pagination` (cursor load-more scroll up) | `getMessagesSnapshot` / `observeMessages` | `scrollDecelerationMetric` on load-more | p95 frame < 16.6 ms |
| 12 | **Background / Foreground Transitions** | `backgroundAndForegroundTransitions` (`StartupMode.HOT`) | WebSocket reconnect & pending queue flush | `testBackgroundForegroundTransition` | < 500 ms resume |

---

## 2. How to Run

### Desktop (JVM) — Automated Suite
```bash
./benchmarks/desktop/run_desktop_benchmarks.sh
# or directly:
./kotlin test -m shared -p jvm
```
Runs [ChatPerformanceBenchmarkTest.kt](../shared/test@jvm/ChatPerformanceBenchmarkTest.kt), printing `dbInit`, `bulkInsert`, `observeConversations p95`, `observeMessages(2000) p95`, `searchCachedParticipants(2000) p95`, WebSocket encode/decode throughput, and heap delta, and fails if any budget is exceeded.

### Android — Live Emulator / Device Runner
Ensure the app is installed on a connected `adb` device/emulator (`./kotlin run -m androidApp`), then run:
```bash
./benchmarks/android/run_android_live_benchmarks.sh 5
```
Measures Cold Startup (`am start -S -W`), Hot/Warm Resume (`am start -W`), Frame Timing & Jank (`dumpsys gfxinfo com.ranjan.somiq`), and Memory PSS/RSS (`dumpsys meminfo com.ranjan.somiq`).

For full Jetpack **Macrobenchmark** (`androidx.benchmark:benchmark-macro-junit4`) runs in Android Studio, use [SomiqMacrobenchmarkTests.kt](../benchmarks/android/SomiqMacrobenchmarkTests.kt), [BenchmarkConfig.kt](../benchmarks/android/BenchmarkConfig.kt), and [BenchmarkActions.kt](../benchmarks/android/BenchmarkActions.kt) in a Gradle `com.android.test` benchmark module targeting `com.ranjan.somiq` (UI elements expose stable `Modifier.testTag` IDs listed in `BenchmarkConfig.Tags`).

### iOS — XCTest Performance Suite
Attach [SomiqPerformanceTests.swift](../benchmarks/ios/SomiqPerformanceTests.swift) to a `SomiqUITests` target in `iosApp/module.xcodeproj` and run via Xcode Test (`⌘U`) or `xcodebuild test` against a physical iOS device or simulator.
