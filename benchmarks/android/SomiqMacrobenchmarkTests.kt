package com.ranjan.somiq.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.Direction
import com.ranjan.somiq.benchmark.BenchmarkActions.flingVertical
import com.ranjan.somiq.benchmark.BenchmarkActions.tapTag
import com.ranjan.somiq.benchmark.BenchmarkActions.typeIntoTag
import com.ranjan.somiq.benchmark.BenchmarkActions.waitForTag
import com.ranjan.somiq.benchmark.BenchmarkConfig.DEFAULT_ITERATIONS
import com.ranjan.somiq.benchmark.BenchmarkConfig.PACKAGE_NAME
import com.ranjan.somiq.benchmark.BenchmarkConfig.Tags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 12 Android Macrobenchmark Tests for Somiq.
 * Reference: https://medium.com/@prakash_ranjan/benchmark-your-android-app-12-tests-every-developer-should-run-ca95862789ee
 *
 * Host these files inside a Gradle `com.android.test` Macrobenchmark module targeting `com.ranjan.somiq`
 * (requires `androidx.benchmark:benchmark-macro-junit4`), or run the companion live CLI runner
 * `benchmarks/android/run_android_live_benchmarks.sh` directly against an Amper-built APK.
 */
@RunWith(AndroidJUnit4::class)
class SomiqMacrobenchmarkTests {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    /** 1. Cold Startup */
    @Test
    fun coldStartup() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(StartupTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.COLD,
        compilationMode = CompilationMode.Partial(),
    ) {
        pressHome()
        startActivityAndWait()
    }

    /** 2. Warm & Hot Startup */
    @Test
    fun warmAndHotStartup() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(StartupTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        pressHome()
        startActivityAndWait()
    }

    /** 3. Scrolling Performance (Chat List & Feed) */
    @Test
    fun scrollingPerformance() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        flingVertical(Tags.CHAT_LIST, Direction.DOWN)
        flingVertical(Tags.CHAT_LIST, Direction.UP)
    }

    /** 4. Navigation Performance (Chat List -> New Chat -> Back) */
    @Test
    fun navigationPerformance() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        tapTag(Tags.CHAT_NEW_FAB)
        waitForTag(Tags.NEW_CHAT_SEARCH_INPUT)
        device.pressBack()
    }

    /** 5. Search UI Responsiveness */
    @Test
    fun searchUiResponsiveness() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        tapTag(Tags.CHAT_NEW_FAB)
        typeIntoTag(Tags.NEW_CHAT_SEARCH_INPUT, "a")
        waitForTag(Tags.NEW_CHAT_USER_LIST)
    }

    /** 6. Search Filtering Execution Time */
    @Test
    fun searchFilteringExecution() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric(), MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        tapTag(Tags.CHAT_NEW_FAB)
        listOf("r", "ra", "ran", "ranj").forEach { query ->
            typeIntoTag(Tags.NEW_CHAT_SEARCH_INPUT, query)
        }
    }

    /** 7. Database Query Performance (Offline Room Chat Hydration) */
    @Test
    fun databaseQueryPerformance() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.COLD,
    ) {
        startActivityAndWait()
        waitForTag(Tags.CHAT_LIST)
    }

    /** 8. Image Loading and Scrolling */
    @Test
    fun imageLoadingAndScrolling() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric(), MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        flingVertical(Tags.CHAT_LIST, Direction.DOWN, speed = 5_000)
    }

    /** 9. Animation Performance (Composer Banner, Reaction Pill & Scroll-to-Bottom FAB) */
    @Test
    fun animationPerformance() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        flingVertical(Tags.CONVERSATION_MESSAGE_LIST, Direction.UP)
        flingVertical(Tags.CONVERSATION_MESSAGE_LIST, Direction.DOWN)
    }

    /** 10. Memory Usage */
    @Test
    fun memoryUsage() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        flingVertical(Tags.CHAT_LIST, Direction.DOWN)
        tapTag(Tags.CHAT_NEW_FAB)
        device.pressBack()
    }

    /** 11. Pagination */
    @Test
    fun pagination() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.WARM,
    ) {
        startActivityAndWait()
        repeat(3) {
            flingVertical(Tags.CONVERSATION_MESSAGE_LIST, Direction.UP)
        }
    }

    /** 12. Background and Foreground Transitions */
    @Test
    fun backgroundAndForegroundTransitions() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
        iterations = DEFAULT_ITERATIONS,
        startupMode = StartupMode.HOT,
    ) {
        startActivityAndWait()
        pressHome()
        device.waitForIdle()
        startActivityAndWait()
    }
}
