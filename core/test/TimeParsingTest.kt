package com.ranjan.somiq.core.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimeParsingTest {

    @Test
    fun `parseIsoToEpochMillis handles UTC fractional seconds and timezone offsets`() {
        val utcMillis = parseIsoToEpochMillis("2026-12-12T03:05:00Z")
        val offsetMillis = parseIsoToEpochMillis("2026-12-12T08:35:00+05:30")
        val fracMillis = parseIsoToEpochMillis("2026-12-12T03:05:00.250Z")

        assertTrue(utcMillis > 0L)
        assertEquals(utcMillis, offsetMillis)
        assertEquals(utcMillis + 250L, fracMillis)
    }

    @Test
    fun `parseIsoToEpochMillis returns 0L for invalid strings`() {
        assertEquals(0L, parseIsoToEpochMillis(""))
        assertEquals(0L, parseIsoToEpochMillis("not-a-timestamp"))
        assertEquals(0L, parseIsoToEpochMillis("2026-13-40T00:00:00Z"))
    }
}
