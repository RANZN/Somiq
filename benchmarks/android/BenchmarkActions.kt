package com.ranjan.somiq.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/**
 * Reusable UI Automator helpers for Somiq Macrobenchmark flows.
 */
object BenchmarkActions {

    fun MacrobenchmarkScope.waitForTag(
        tag: String,
        timeoutMs: Long = BenchmarkConfig.TIMEOUT_MS,
    ): UiObject2 {
        device.wait(Until.hasObject(By.res(tag)), timeoutMs)
        return device.findObject(By.res(tag))
            ?: error("Unable to find node with testTag=$tag")
    }

    fun MacrobenchmarkScope.tapTag(tag: String) {
        waitForTag(tag).click()
        device.waitForIdle()
    }

    fun MacrobenchmarkScope.flingVertical(tag: String, direction: Direction = Direction.DOWN, speed: Int = 4_000) {
        val list = waitForTag(tag)
        list.setGestureMargin(device.displayWidth / 10)
        list.fling(direction, speed)
        device.waitForIdle()
    }

    fun MacrobenchmarkScope.typeIntoTag(tag: String, text: String) {
        val field = waitForTag(tag)
        field.click()
        field.text = text
        device.waitForIdle()
    }
}
