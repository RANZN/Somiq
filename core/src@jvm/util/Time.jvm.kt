package com.ranjan.somiq.core.util

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun formatLocalTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(epochMillis))
}

actual fun formatLocalShortDate(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochMillis))
}

actual fun localDayKey(epochMillis: Long): Long {
    if (epochMillis <= 0L) return 0L
    val offsetMs = TimeZone.getDefault().getOffset(epochMillis)
    return (epochMillis + offsetMs) / 86_400_000L
}
