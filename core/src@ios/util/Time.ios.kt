package com.ranjan.somiq.core.util

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970

actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

actual fun formatLocalTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val date = NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0)
    val formatter = NSDateFormatter().apply {
        dateStyle = NSDateFormatterNoStyle
        timeStyle = NSDateFormatterShortStyle
    }
    return formatter.stringFromDate(date)
}

actual fun formatLocalShortDate(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val date = NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0)
    val formatter = NSDateFormatter().apply {
        dateFormat = "MMM d"
    }
    return formatter.stringFromDate(date)
}

actual fun localDayKey(epochMillis: Long): Long {
    if (epochMillis <= 0L) return 0L
    val date = NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0)
    val tzOffsetSec = NSTimeZone.localTimeZone.secondsFromGMTForDate(date)
    return (epochMillis / 1000L + tzOffsetSec) / 86_400L
}
